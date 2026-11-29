package com.example.engine.luau

import com.example.engine.BrickColor
import com.example.engine.Color3
import com.example.engine.DataModelTreeOps
import com.example.engine.NormalId
import com.example.engine.OutputLogLevel
import com.example.engine.PartType
import com.example.engine.PlaceTemplates
import com.example.engine.RobloxInstance
import com.example.engine.RobloxMaterial
import com.example.engine.SurfaceType
import com.example.engine.UDim2
import com.example.engine.Vector3
import com.example.ui.editor.UDim2Parsed
import com.example.ui.editor.formatUdim2
import com.example.ui.editor.parseUdim2
import java.util.UUID
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import org.json.JSONArray
import org.json.JSONObject
import org.luaj.vm2.Globals
import org.luaj.vm2.LuaBoolean
import org.luaj.vm2.LuaError
import org.luaj.vm2.LuaTable
import org.luaj.vm2.LuaValue
import org.luaj.vm2.Varargs
import org.luaj.vm2.lib.OneArgFunction
import org.luaj.vm2.lib.ThreeArgFunction
import org.luaj.vm2.lib.TwoArgFunction
import org.luaj.vm2.lib.VarArgFunction
import org.luaj.vm2.lib.ZeroArgFunction
import org.luaj.vm2.lib.jse.JsePlatform

data class PluginToolbarButtonRuntime(
  val pluginId: String,
  val pluginName: String,
  val toolbarName: String,
  val buttonId: String,
  val text: String,
  val tooltip: String,
  val iconAsset: String,
  val active: Boolean = false,
  val enabled: Boolean = true,
)

data class PluginDockWidgetRuntime(
  val widgetId: String,
  val pluginId: String,
  val pluginName: String,
  val title: String,
  val enabled: Boolean,
  val initialDockState: String,
  val floatWidthDp: Float,
  val floatHeightDp: Float,
  val rootInstance: RobloxInstance,
)

interface LuauEngineHost {
  fun getServices(): List<RobloxInstance>
  fun commitServices(newServices: List<RobloxInstance>)
  fun getSelectedIds(): Set<String>
  fun setSelectedIds(ids: Set<String>)
  fun isPlaytesting(): Boolean
  fun onSetWaypoint(name: String)
  fun onLog(message: String, level: OutputLogLevel)
  fun onClearOutput()
  fun onUpsertToolbarButton(button: PluginToolbarButtonRuntime)
  fun onUpsertDockWidget(widget: PluginDockWidgetRuntime)
}

/**
 * Sandboxed LuaJ runtime with Luau preprocessing, live DataModel reflection,
 * Roblox globals, Plugin API (`CreateToolbar`, `CreateDockWidgetPluginGui`),
 * and UI signal dispatch.
 */
class RobloxLuauEngine(
  private val host: LuauEngineHost,
  private val coroutineScope: CoroutineScope? = null,
) {
  private val globals: Globals = JsePlatform.standardGlobals()
  private val startNano = System.nanoTime()

  // Live mutable mirror indexed by instance ID
  private val nodeMap = LinkedHashMap<String, RobloxInstance>()
  private val parentMap = LinkedHashMap<String, String?>() // childId -> parentId (null = DataModel root)
  private val rootServiceIds = mutableListOf<String>()
  private val proxyCache = LinkedHashMap<String, LuaTable>()
  private val signalsMap = LinkedHashMap<String, MutableMap<String, RobloxLuaDatatypes.LuaSignal>>()
  private val moduleCache = LinkedHashMap<String, LuaValue>()

  // Plugin state maps
  private val pluginTrees = LinkedHashMap<String, List<RobloxInstance>>()
  private val widgetHosts = LinkedHashMap<String, PluginDockWidgetRuntime>() // widgetId -> state
  private val toolbarButtons = LinkedHashMap<String, Pair<PluginToolbarButtonRuntime, RobloxLuaDatatypes.LuaSignal>>()
  private var dirtyTree = false
  private var batchDepth = 0

  // Playtest runtime state & persistent RunService signals
  private val heartbeatSignal = RobloxLuaDatatypes.LuaSignal()
  private val renderSteppedSignal = RobloxLuaDatatypes.LuaSignal()
  private val steppedSignal = RobloxLuaDatatypes.LuaSignal()
  private var localPlayerId: String? = null
  private val playerAddedSignal = RobloxLuaDatatypes.LuaSignal()
  private val playerRemovingSignal = RobloxLuaDatatypes.LuaSignal()

  init {
    RobloxLuaDatatypes.installGlobals(globals)
    installPrintWarnError()
    installTaskAndTime()
    installInstanceConstructor()
    installRequire()
    installGameAndWorkspace()
  }

  fun syncFromHost() {
    val services = host.getServices()
    nodeMap.clear()
    parentMap.clear()
    rootServiceIds.clear()
    fun indexSubtree(node: RobloxInstance, parentId: String?) {
      nodeMap[node.id] = node
      parentMap[node.id] = parentId
      if (parentId == null) rootServiceIds.add(node.id)
      node.children.forEach { indexSubtree(it, node.id) }
    }
    services.forEach { indexSubtree(it, null) }
    pluginTrees.forEach { (pluginId, roots) ->
      roots.forEach { indexSubtree(it, "__PLUGIN__$pluginId") }
    }
    // Also keep widget subtrees indexed so live UI updates work seamlessly
    widgetHosts.values.forEach { w ->
      indexSubtree(w.rootInstance, "__WIDGET_ROOT__")
    }
  }

  private fun forceFlushNow() {
    dirtyTree = false
    val rebuiltServices = rootServiceIds.mapNotNull { rebuildSubtree(it) }
    host.commitServices(rebuiltServices)
    val updatedWidgets = widgetHosts.entries.toList()
    for ((wId, w) in updatedWidgets) {
      val rebuiltRoot = rebuildSubtree(w.rootInstance.id) ?: w.rootInstance
      val next = w.copy(
        title = rebuiltRoot.attributes["Title"] ?: rebuiltRoot.name,
        enabled = rebuiltRoot.attributes["Enabled"]?.toBooleanStrictOrNull() ?: w.enabled,
        rootInstance = rebuiltRoot,
      )
      widgetHosts[wId] = next
      host.onUpsertDockWidget(next)
    }
  }

  private fun flushIfDirty() {
    if (!dirtyTree || batchDepth > 0) return
    forceFlushNow()
  }

  private fun rebuildSubtree(id: String): RobloxInstance? {
    val base = nodeMap[id] ?: return null
    val rebuiltChildren = base.children.mapNotNull { rebuildSubtree(it.id) }
    return base.copy(children = rebuiltChildren)
  }

  private inline fun <T> runInTransaction(block: () -> T): T {
    syncFromHost()
    batchDepth++
    return try {
      block()
    } finally {
      batchDepth = (batchDepth - 1).coerceAtLeast(0)
      flushIfDirty()
    }
  }

  fun executeCommand(rawCommand: String): Result<String> {
    return runInTransaction {
      try {
        globals.set("script", LuaValue.NIL)
        globals.set("plugin", LuaValue.NIL)
        val trimmed = rawCommand.trim()
        val lua = LuauPreprocessor.preprocess(trimmed)
        val chunk = globals.load(lua, "CommandBar")
        val ret = chunk.call()
        val msg = if (!ret.isnil()) ret.tojstring() else ""
        Result.success(msg)
      } catch (e: LuaError) {
        val msg = cleanLuaError(e.message)
        host.onLog(msg, OutputLogLevel.Error)
        Result.failure(e)
      } catch (t: Throwable) {
        val msg = t.message ?: t.toString()
        host.onLog(msg, OutputLogLevel.Error)
        Result.failure(t)
      }
    }
  }

  fun executeScript(
    source: String,
    scriptInstanceId: String? = null,
    pluginId: String? = null,
    pluginName: String? = null,
    chunkName: String = "Script",
  ): Result<LuaValue> {
    return runInTransaction {
      try {
        val scriptProxy =
          scriptInstanceId?.let { id -> nodeMap[id]?.let { proxyFor(it.id) } }
            ?: run {
              val temp = RobloxInstance(className = "Script", name = chunkName, attributes = mapOf("Source" to source))
              nodeMap[temp.id] = temp
              proxyFor(temp.id)
            }
        globals.set("script", scriptProxy)
        if (pluginId != null) {
          globals.set("plugin", createPluginObject(pluginId, pluginName ?: chunkName))
        } else {
          globals.set("plugin", LuaValue.NIL)
        }
        val lua = LuauPreprocessor.preprocess(source)
        val chunk = globals.load(lua, chunkName)
        val res = chunk.call()
        Result.success(res)
      } catch (e: LuaError) {
        val msg = "[$chunkName] ${cleanLuaError(e.message)}"
        host.onLog(msg, OutputLogLevel.Error)
        Result.failure(e)
      } catch (t: Throwable) {
        val msg = "[$chunkName] ${t.message ?: t.toString()}"
        host.onLog(msg, OutputLogLevel.Error)
        Result.failure(t)
      }
    }
  }

  fun mountPluginInstanceTree(
    pluginId: String,
    pluginName: String,
    roots: List<RobloxInstance>,
    fallbackSource: String? = null,
  ) {
    unmountPlugin(pluginId)
    pluginTrees[pluginId] = roots
    runInTransaction {
      // Index plugin tree privately under __PLUGIN__ so script:FindFirstChild / require works inside plugins!
      fun indexPluginNode(node: RobloxInstance, pId: String?) {
        nodeMap[node.id] = node
        parentMap[node.id] = pId
        node.children.forEach { indexPluginNode(it, node.id) }
      }
      roots.forEach { indexPluginNode(it, "__PLUGIN__$pluginId") }

      val scripts = mutableListOf<RobloxInstance>()
      fun collectScripts(list: List<RobloxInstance>) {
        for (n in list) {
          val disabled = n.attributes["Disabled"]?.toBooleanStrictOrNull() ?: false
          if ((n.className == "Script" || n.className == "LocalScript") && !disabled) {
            scripts.add(n)
          }
          collectScripts(n.children)
        }
      }
      collectScripts(roots)

      if (scripts.isNotEmpty()) {
        for (scr in scripts) {
          val src = scr.attributes["Source"].orEmpty()
          if (src.isNotBlank()) {
            executeScript(
              source = src,
              scriptInstanceId = scr.id,
              pluginId = pluginId,
              pluginName = pluginName,
              chunkName = "${pluginName}.${scr.name}",
            )
          }
        }
      } else if (!fallbackSource.isNullOrBlank()) {
        executeScript(
          source = fallbackSource,
          scriptInstanceId = roots.firstOrNull()?.id,
          pluginId = pluginId,
          pluginName = pluginName,
          chunkName = pluginName,
        )
      }
    }
  }

  fun unmountPlugin(pluginId: String) {
    pluginTrees.remove(pluginId)
    val btnKeys = toolbarButtons.keys.filter { it.startsWith("$pluginId::") }
    btnKeys.forEach { toolbarButtons.remove(it) }
    val wKeys = widgetHosts.filterValues { it.pluginId == pluginId }.keys.toList()
    wKeys.forEach { widgetHosts.remove(it) }
  }

  fun fireToolbarButtonClick(pluginId: String, buttonId: String) {
    val key = "$pluginId::$buttonId"
    val pair = toolbarButtons[key] ?: return
    runInTransaction {
      pair.second.fire(onError = { err -> host.onLog("Plugin [$buttonId] Click error: $err", OutputLogLevel.Error) })
    }
  }

  fun fireGuiButtonClick(instanceId: String) {
    val sigs = signalsMap[instanceId] ?: return
    runInTransaction {
      sigs["MouseButton1Click"]?.fire(onError = { err -> host.onLog("UI Click error: $err", OutputLogLevel.Error) })
      sigs["Activated"]?.fire(onError = { err -> host.onLog("UI Activated error: $err", OutputLogLevel.Error) })
    }
  }

  fun setWidgetEnabled(widgetId: String, enabled: Boolean) {
    val w = widgetHosts[widgetId] ?: return
    runInTransaction {
      val root = nodeMap[w.rootInstance.id] ?: w.rootInstance
      nodeMap[root.id] = root.copy(attributes = root.attributes + ("Enabled" to enabled.toString()))
      dirtyTree = true
    }
  }

  fun updateWidgetGuiText(instanceId: String, newText: String) {
    runInTransaction {
      val existing = nodeMap[instanceId] ?: return@runInTransaction
      nodeMap[instanceId] = existing.copy(attributes = existing.attributes + ("Text" to newText))
      dirtyTree = true
      signalsMap[instanceId]?.get("Changed")?.fire(LuaValue.valueOf("Text"))
    }
  }

  fun setPlaytestLocalPlayer(playerId: String?) {
    localPlayerId = playerId
    if (playerId != null && playerAddedSignal.hasListeners()) {
      runInTransaction {
        if (nodeMap.containsKey(playerId)) {
          playerAddedSignal.fire(proxyFor(playerId)) { err ->
            host.onLog("Players.PlayerAdded error: $err", OutputLogLevel.Error)
          }
        }
      }
    }
  }

  fun resetPlaytestRuntime() {
    localPlayerId = null
    heartbeatSignal.clear()
    renderSteppedSignal.clear()
    steppedSignal.clear()
    playerAddedSignal.clear()
    playerRemovingSignal.clear()
    signalsMap.clear()
    moduleCache.clear()
    proxyCache.clear()
  }

  fun hasRunServiceListeners(): Boolean =
    heartbeatSignal.hasListeners() || renderSteppedSignal.hasListeners() || steppedSignal.hasListeners()

  fun hasSignalConnections(instId: String, signalName: String): Boolean =
    signalsMap[instId]?.get(signalName)?.hasListeners() == true

  fun fireRunServiceStep(dtSec: Float) {
    if (!hasRunServiceListeners()) return
    runInTransaction {
      val dtLua = LuaValue.valueOf(dtSec.toDouble())
      val elapsedLua = LuaValue.valueOf((System.nanoTime() - startNano) / 1_000_000_000.0)
      if (steppedSignal.hasListeners()) {
        steppedSignal.fire(elapsedLua, dtLua) { err ->
          host.onLog("RunService.Stepped error: $err", OutputLogLevel.Error)
        }
      }
      if (renderSteppedSignal.hasListeners()) {
        renderSteppedSignal.fire(dtLua) { err ->
          host.onLog("RunService.RenderStepped error: $err", OutputLogLevel.Error)
        }
      }
      if (heartbeatSignal.hasListeners()) {
        heartbeatSignal.fire(dtLua) { err ->
          host.onLog("RunService.Heartbeat error: $err", OutputLogLevel.Error)
        }
      }
    }
  }

  fun firePartTouched(worldPartId: String, charPartId: String) {
    val worldSig = signalsMap[worldPartId]?.get("Touched")?.takeIf { it.hasListeners() }
    val charSig = signalsMap[charPartId]?.get("Touched")?.takeIf { it.hasListeners() }
    if (worldSig == null && charSig == null) return
    runInTransaction {
      if (worldSig != null && nodeMap.containsKey(charPartId)) {
        worldSig.fire(proxyFor(charPartId)) { err ->
          host.onLog("Touched handler error: $err", OutputLogLevel.Error)
        }
      }
      if (charSig != null && nodeMap.containsKey(worldPartId)) {
        charSig.fire(proxyFor(worldPartId)) { err ->
          host.onLog("Character Touched error: $err", OutputLogLevel.Error)
        }
      }
    }
  }

  fun fireHumanoidDied(humanoidId: String) {
    val diedSig = signalsMap[humanoidId]?.get("Died")?.takeIf { it.hasListeners() } ?: return
    runInTransaction {
      diedSig.fire { err ->
        host.onLog("Humanoid.Died error: $err", OutputLogLevel.Error)
      }
    }
  }

  fun firePlayerChatted(playerId: String, message: String) {
    val chattedSig = signalsMap[playerId]?.get("Chatted")?.takeIf { it.hasListeners() } ?: return
    runInTransaction {
      chattedSig.fire(LuaValue.valueOf(message), LuaValue.NIL) { err ->
        host.onLog("Player.Chatted error: $err", OutputLogLevel.Error)
      }
    }
  }

  fun getActiveWidgets(): List<PluginDockWidgetRuntime> = widgetHosts.values.toList()

  fun getToolbarButtons(): List<PluginToolbarButtonRuntime> = toolbarButtons.values.map { it.first }

  private fun cleanLuaError(raw: String?): String {
    if (raw.isNullOrBlank()) return "Luau runtime error"
    return raw.substringAfterLast("vm error:").trim()
  }

  private fun installPrintWarnError() {
    globals.set("print", object : VarArgFunction() {
      override fun invoke(args: Varargs): Varargs {
        val msg = (1..args.narg()).joinToString(" ") { args.arg(it).tojstring() }
        host.onLog(msg, OutputLogLevel.Print)
        return LuaValue.NIL
      }
    })
    globals.set("warn", object : VarArgFunction() {
      override fun invoke(args: Varargs): Varargs {
        val msg = (1..args.narg()).joinToString(" ") { args.arg(it).tojstring() }
        host.onLog(msg, OutputLogLevel.Warning)
        return LuaValue.NIL
      }
    })
    globals.set("error", object : VarArgFunction() {
      override fun invoke(args: Varargs): Varargs {
        val msg = args.optjstring(1, "Script error")
        throw LuaError(msg)
      }
    })
  }

  private fun installTaskAndTime() {
    globals.set("tick", object : ZeroArgFunction() {
      override fun call() = LuaValue.valueOf((System.nanoTime() - startNano) / 1_000_000_000.0)
    })
    globals.set("wait", object : VarArgFunction() {
      override fun invoke(args: Varargs) = LuaValue.valueOf(args.optdouble(1, 0.03))
    })
    val taskLib = LuaTable()
    taskLib.rawset("wait", object : VarArgFunction() {
      override fun invoke(args: Varargs) = LuaValue.valueOf(args.optdouble(1, 0.016))
    })
    val spawnFn = object : VarArgFunction() {
      override fun invoke(args: Varargs): Varargs {
        val fn = args.checkfunction(1)
        val rest = Array(maxOf(0, args.narg() - 1)) { idx -> args.arg(idx + 2) }
        try {
          fn.invoke(LuaValue.varargsOf(rest))
        } catch (t: Throwable) {
          host.onLog("task.spawn error: ${cleanLuaError(t.message)}", OutputLogLevel.Error)
        }
        return LuaValue.NIL
      }
    }
    taskLib.rawset("spawn", spawnFn)
    taskLib.rawset("defer", spawnFn)
    taskLib.rawset("delay", object : VarArgFunction() {
      override fun invoke(args: Varargs): Varargs {
        val secs = args.optdouble(1, 0.0).coerceIn(0.0, 15.0)
        val fn = args.checkfunction(2)
        val rest = Array(maxOf(0, args.narg() - 2)) { idx -> args.arg(idx + 3) }
        if (coroutineScope != null && secs > 0.0) {
          coroutineScope.launch {
            delay((secs * 1000.0).toLong())
            runInTransaction {
              try {
                fn.invoke(LuaValue.varargsOf(rest))
              } catch (t: Throwable) {
                host.onLog("task.delay error: ${cleanLuaError(t.message)}", OutputLogLevel.Error)
              }
            }
          }
        } else {
          try {
            fn.invoke(LuaValue.varargsOf(rest))
          } catch (t: Throwable) {
            host.onLog("task.delay error: ${cleanLuaError(t.message)}", OutputLogLevel.Error)
          }
        }
        return LuaValue.NIL
      }
    })
    taskLib.rawset("cancel", object : OneArgFunction() {
      override fun call(arg: LuaValue) = LuaValue.NIL
    })
    globals.set("task", taskLib)
    globals.set("spawn", spawnFn)
    globals.set("delay", taskLib.rawget("delay"))
  }

  private fun installInstanceConstructor() {
    val instLib = LuaTable()
    instLib.rawset("new", object : TwoArgFunction() {
      override fun call(clsArg: LuaValue, parentArg: LuaValue): LuaValue {
        val cls = clsArg.checkjstring()
        val created = PlaceTemplates.createDefaultInstance(cls)
        nodeMap[created.id] = created
        parentMap[created.id] = null
        if (!parentArg.isnil()) {
          val pId = extractInstanceId(parentArg)
          if (pId != null) setParentInternal(created.id, pId)
        }
        return proxyFor(created.id)
      }
    })
    globals.set("Instance", instLib)
  }

  private fun installRequire() {
    globals.set("require", object : OneArgFunction() {
      override fun call(arg: LuaValue): LuaValue {
        val modId = extractInstanceId(arg)
          ?: throw LuaError("Attempted to require a non-ModuleScript value")
        moduleCache[modId]?.let { return it }
        val inst = nodeMap[modId]
          ?: throw LuaError("ModuleScript '$modId' not found")
        val src = inst.attributes["Source"].orEmpty()
        val prevScript = globals.get("script")
        return try {
          globals.set("script", proxyFor(modId))
          val lua = LuauPreprocessor.preprocess(src)
          val result = globals.load(lua, inst.name).call()
          moduleCache[modId] = result
          result
        } finally {
          globals.set("script", prevScript)
        }
      }
    })
  }

  private fun installGameAndWorkspace() {
    val gameTbl = LuaTable()
    gameTbl.rawset(RobloxLuaDatatypes.KEY_TYPE, LuaValue.valueOf("DataModel"))
    val mt = LuaTable()
    mt.rawset("__index", object : TwoArgFunction() {
      override fun call(self: LuaValue, key: LuaValue): LuaValue {
        val name = key.tojstring()
        return when (name) {
          "GetService" -> object : TwoArgFunction() {
            override fun call(s: LuaValue, svcName: LuaValue) = getOrCreateServiceProxy(svcName.checkjstring())
          }
          "FindFirstChild" -> object : TwoArgFunction() {
            override fun call(s: LuaValue, childName: LuaValue): LuaValue {
              val target = rootServiceIds.mapNotNull { nodeMap[it] }.firstOrNull { it.name == childName.tojstring() }
              return if (target != null) proxyFor(target.id) else LuaValue.NIL
            }
          }
          "GetChildren" -> object : OneArgFunction() {
            override fun call(s: LuaValue): LuaValue {
              val arr = LuaTable()
              rootServiceIds.forEachIndexed { idx, id -> arr.rawset(idx + 1, proxyFor(id)) }
              return arr
            }
          }
          "Workspace", "workspace" -> getOrCreateServiceProxy("Workspace")
          "Name" -> LuaValue.valueOf("Game")
          "ClassName" -> LuaValue.valueOf("DataModel")
          else -> getOrCreateServiceProxy(name)
        }
      }
    })
    mt.rawset("__tostring", object : OneArgFunction() {
      override fun call(a: LuaValue) = LuaValue.valueOf("Game")
    })
    gameTbl.setmetatable(mt)
    globals.set("game", gameTbl)
    globals.set("workspace", getOrCreateServiceProxy("Workspace"))
  }

  private fun getOrCreateServiceProxy(serviceName: String): LuaValue {
    return when (serviceName) {
      "Selection" -> createSelectionService()
      "ChangeHistoryService" -> createChangeHistoryService()
      "TweenService" -> createTweenService()
      "HttpService" -> createHttpService()
      "CollectionService" -> createCollectionService()
      "RunService" -> createRunService()
      "LogService" -> createLogService()
      "Players" -> createPlayersService()
      else -> {
        val existing = rootServiceIds.mapNotNull { nodeMap[it] }.firstOrNull {
          it.className == serviceName || it.name == serviceName
        }
        if (existing != null) {
          proxyFor(existing.id)
        } else {
          val created = RobloxInstance(id = "SVC_$serviceName", className = serviceName, name = serviceName, isService = true)
          nodeMap[created.id] = created
          parentMap[created.id] = null
          rootServiceIds.add(created.id)
          dirtyTree = true
          proxyFor(created.id)
        }
      }
    }
  }

  private fun createPlayersService(): LuaTable {
    val existing = rootServiceIds.mapNotNull { nodeMap[it] }.firstOrNull {
      it.className == "Players" || it.name == "Players"
    }
    val playersSvcId =
      existing?.id ?: run {
        val created = RobloxInstance(id = "SVC_Players", className = "Players", name = "Players", isService = true)
        nodeMap[created.id] = created
        parentMap[created.id] = null
        rootServiceIds.add(created.id)
        dirtyTree = true
        created.id
      }

    fun resolveLocalPlayer(): RobloxInstance? {
      val svc = nodeMap[playersSvcId] ?: return null
      return localPlayerId?.let { nodeMap[it] } ?: svc.children.firstOrNull { it.className == "Player" }
    }

    val tbl = LuaTable()
    tbl.rawset(RobloxLuaDatatypes.KEY_TYPE, LuaValue.valueOf("Instance"))
    tbl.rawset(RobloxLuaDatatypes.KEY_RAW, LuaValue.valueOf(playersSvcId))
    val mt = LuaTable()
    mt.rawset("__index", object : TwoArgFunction() {
      override fun call(self: LuaValue, key: LuaValue): LuaValue {
        return when (key.tojstring()) {
          "LocalPlayer" -> resolveLocalPlayer()?.let { proxyFor(it.id) } ?: LuaValue.NIL
          "PlayerAdded" -> playerAddedSignal.toLuaTable()
          "PlayerRemoving" -> playerRemovingSignal.toLuaTable()
          "GetPlayers" -> object : OneArgFunction() {
            override fun call(s: LuaValue): LuaValue {
              val arr = LuaTable()
              val players = nodeMap[playersSvcId]?.children?.filter { it.className == "Player" }.orEmpty()
              players.forEachIndexed { idx, p -> arr.rawset(idx + 1, proxyFor(p.id)) }
              return arr
            }
          }
          "GetPlayerFromCharacter" -> object : TwoArgFunction() {
            override fun call(s: LuaValue, charArg: LuaValue): LuaValue {
              val charId = extractInstanceId(charArg) ?: return LuaValue.NIL
              val players = nodeMap[playersSvcId]?.children?.filter { it.className == "Player" }.orEmpty()
              val matched = players.firstOrNull { p ->
                val live = nodeMap[p.id] ?: p
                live.attributes["CharacterId"] == charId || live.name == nodeMap[charId]?.name
              }
              return if (matched != null) proxyFor(matched.id) else LuaValue.NIL
            }
          }
          else -> readInstanceMember(playersSvcId, key.tojstring())
        }
      }
    })
    mt.rawset("__newindex", object : ThreeArgFunction() {
      override fun call(self: LuaValue, key: LuaValue, value: LuaValue): LuaValue {
        writeInstanceProperty(playersSvcId, key.tojstring(), value)
        return LuaValue.NIL
      }
    })
    mt.rawset("__eq", object : TwoArgFunction() {
      override fun call(a: LuaValue, b: LuaValue) =
        LuaBoolean.valueOf(extractInstanceId(a) == extractInstanceId(b))
    })
    mt.rawset("__tostring", object : OneArgFunction() {
      override fun call(a: LuaValue) = LuaValue.valueOf("Players")
    })
    tbl.setmetatable(mt)
    return tbl
  }

  // ---- Roblox Studio Services ----
  private fun createSelectionService(): LuaTable {
    val svc = LuaTable()
    svc.rawset(RobloxLuaDatatypes.KEY_TYPE, LuaValue.valueOf("Instance"))
    svc.rawset("ClassName", LuaValue.valueOf("Selection"))
    svc.rawset("Name", LuaValue.valueOf("Selection"))
    svc.rawset("Get", object : OneArgFunction() {
      override fun call(s: LuaValue): LuaValue {
        val arr = LuaTable()
        val ids = host.getSelectedIds().toList()
        var idx = 1
        for (id in ids) {
          if (nodeMap.containsKey(id)) arr.rawset(idx++, proxyFor(id))
        }
        return arr
      }
    })
    svc.rawset("Set", object : TwoArgFunction() {
      override fun call(s: LuaValue, tbl: LuaValue): LuaValue {
        val nextIds = linkedSetOf<String>()
        if (tbl.istable()) {
          val len = tbl.length()
          for (i in 1..len) {
            extractInstanceId(tbl.rawget(i))?.let { nextIds.add(it) }
          }
        }
        host.setSelectedIds(nextIds)
        return LuaValue.NIL
      }
    })
    return svc
  }

  private fun createChangeHistoryService(): LuaTable {
    val svc = LuaTable()
    svc.rawset(RobloxLuaDatatypes.KEY_TYPE, LuaValue.valueOf("Instance"))
    svc.rawset("ClassName", LuaValue.valueOf("ChangeHistoryService"))
    svc.rawset("SetWaypoint", object : TwoArgFunction() {
      override fun call(s: LuaValue, nameArg: LuaValue): LuaValue {
        if (dirtyTree) forceFlushNow()
        host.onSetWaypoint(nameArg.optjstring("Script Waypoint"))
        return LuaValue.NIL
      }
    })
    svc.rawset("TryBeginRecording", object : TwoArgFunction() {
      override fun call(s: LuaValue, nameArg: LuaValue) = LuaValue.valueOf(UUID.randomUUID().toString())
    })
    svc.rawset("FinishRecording", object : VarArgFunction() {
      override fun invoke(args: Varargs): Varargs {
        if (dirtyTree) forceFlushNow()
        host.onSetWaypoint("Finish Recording")
        return LuaValue.NIL
      }
    })
    return svc
  }

  private fun createTweenService(): LuaTable {
    val svc = LuaTable()
    svc.rawset(RobloxLuaDatatypes.KEY_TYPE, LuaValue.valueOf("Instance"))
    svc.rawset("Create", object : VarArgFunction() {
      override fun invoke(args: Varargs): Varargs {
        val instArg = args.arg(2)
        val goalsArg = args.arg(4)
        val tween = LuaTable()
        val completed = RobloxLuaDatatypes.LuaSignal()
        tween.rawset("Completed", completed.toLuaTable())
        tween.rawset("Play", object : OneArgFunction() {
          override fun call(s: LuaValue): LuaValue {
            if (instArg.istable() && goalsArg.istable()) {
              for (k in goalsArg.checktable().keys()) {
                instArg.set(k, goalsArg.get(k))
              }
            }
            completed.fire()
            return LuaValue.NIL
          }
        })
        tween.rawset("Cancel", object : OneArgFunction() {
          override fun call(s: LuaValue) = LuaValue.NIL
        })
        return tween
      }
    })
    return svc
  }

  private fun createHttpService(): LuaTable {
    val svc = LuaTable()
    svc.rawset("GenerateGUID", object : VarArgFunction() {
      override fun invoke(args: Varargs): Varargs {
        val wrap = args.optboolean(2, true)
        val id = UUID.randomUUID().toString()
        return LuaValue.valueOf(if (wrap) "{$id}" else id)
      }
    })
    svc.rawset("JSONEncode", object : TwoArgFunction() {
      override fun call(s: LuaValue, v: LuaValue) = LuaValue.valueOf(luaToJson(v).toString())
    })
    svc.rawset("JSONDecode", object : TwoArgFunction() {
      override fun call(s: LuaValue, str: LuaValue): LuaValue {
        val raw = str.checkjstring().trim()
        return if (raw.startsWith("[")) jsonArrayToLua(JSONArray(raw)) else jsonObjToLua(JSONObject(raw))
      }
    })
    return svc
  }

  private fun createCollectionService(): LuaTable {
    val svc = LuaTable()
    fun tagsOf(inst: RobloxInstance): MutableSet<String> =
      inst.attributes["__Tags"].orEmpty().split(",").map { it.trim() }.filter { it.isNotEmpty() }.toMutableSet()

    svc.rawset("AddTag", object : ThreeArgFunction() {
      override fun call(s: LuaValue, instArg: LuaValue, tagArg: LuaValue): LuaValue {
        val id = extractInstanceId(instArg) ?: return LuaValue.NIL
        val inst = nodeMap[id] ?: return LuaValue.NIL
        val set = tagsOf(inst).apply { add(tagArg.checkjstring()) }
        nodeMap[id] = inst.copy(attributes = inst.attributes + ("__Tags" to set.joinToString(",")))
        dirtyTree = true
        return LuaValue.NIL
      }
    })
    svc.rawset("RemoveTag", object : ThreeArgFunction() {
      override fun call(s: LuaValue, instArg: LuaValue, tagArg: LuaValue): LuaValue {
        val id = extractInstanceId(instArg) ?: return LuaValue.NIL
        val inst = nodeMap[id] ?: return LuaValue.NIL
        val set = tagsOf(inst).apply { remove(tagArg.checkjstring()) }
        nodeMap[id] = inst.copy(attributes = inst.attributes + ("__Tags" to set.joinToString(",")))
        dirtyTree = true
        return LuaValue.NIL
      }
    })
    svc.rawset("HasTag", object : ThreeArgFunction() {
      override fun call(s: LuaValue, instArg: LuaValue, tagArg: LuaValue): LuaValue {
        val id = extractInstanceId(instArg) ?: return LuaValue.FALSE
        val inst = nodeMap[id] ?: return LuaValue.FALSE
        return LuaBoolean.valueOf(tagArg.checkjstring() in tagsOf(inst))
      }
    })
    svc.rawset("GetTagged", object : TwoArgFunction() {
      override fun call(s: LuaValue, tagArg: LuaValue): LuaValue {
        val tag = tagArg.checkjstring()
        val arr = LuaTable()
        var idx = 1
        nodeMap.values.filter { tag in tagsOf(it) }.forEach { arr.rawset(idx++, proxyFor(it.id)) }
        return arr
      }
    })
    return svc
  }

  private fun createRunService(): LuaTable {
    val svc = LuaTable()
    svc.rawset(RobloxLuaDatatypes.KEY_TYPE, LuaValue.valueOf("Instance"))
    svc.rawset("ClassName", LuaValue.valueOf("RunService"))
    svc.rawset("Name", LuaValue.valueOf("RunService"))
    svc.rawset("IsStudio", object : OneArgFunction() { override fun call(s: LuaValue) = LuaValue.TRUE })
    svc.rawset("IsEdit", object : OneArgFunction() { override fun call(s: LuaValue) = LuaBoolean.valueOf(!host.isPlaytesting()) })
    svc.rawset("IsRunning", object : OneArgFunction() { override fun call(s: LuaValue) = LuaBoolean.valueOf(host.isPlaytesting()) })
    svc.rawset("IsServer", object : OneArgFunction() { override fun call(s: LuaValue) = LuaValue.TRUE })
    svc.rawset("IsClient", object : OneArgFunction() { override fun call(s: LuaValue) = LuaBoolean.valueOf(host.isPlaytesting()) })
    svc.rawset("Heartbeat", heartbeatSignal.toLuaTable())
    svc.rawset("RenderStepped", renderSteppedSignal.toLuaTable())
    svc.rawset("Stepped", steppedSignal.toLuaTable())
    return svc
  }

  private fun createLogService(): LuaTable {
    val svc = LuaTable()
    svc.rawset("ClearOutput", object : OneArgFunction() {
      override fun call(s: LuaValue): LuaValue {
        host.onClearOutput()
        return LuaValue.NIL
      }
    })
    return svc
  }

  // ---- Plugin API (`plugin:CreateToolbar`, `CreateDockWidgetPluginGui`) ----
  private fun createPluginObject(pluginId: String, pluginName: String): LuaTable {
    val plg = LuaTable()
    plg.rawset(RobloxLuaDatatypes.KEY_TYPE, LuaValue.valueOf("Plugin"))
    plg.rawset("Name", LuaValue.valueOf(pluginName))
    plg.rawset("Activate", object : VarArgFunction() {
      override fun invoke(args: Varargs) = LuaValue.NIL
    })
    plg.rawset("Deactivate", object : OneArgFunction() {
      override fun call(s: LuaValue) = LuaValue.NIL
    })
    plg.rawset("CreateToolbar", object : TwoArgFunction() {
      override fun call(s: LuaValue, nameArg: LuaValue): LuaValue {
        val tbName = nameArg.optjstring(pluginName)
        val tb = LuaTable()
        tb.rawset("Name", LuaValue.valueOf(tbName))
        tb.rawset("CreateButton", object : VarArgFunction() {
          override fun invoke(args: Varargs): Varargs {
            val btnId = args.optjstring(2, "btn_${UUID.randomUUID().toString().take(6)}")
            val tooltip = args.optjstring(3, "")
            val icon = args.optjstring(4, "")
            val text = args.optjstring(5, btnId).ifBlank { btnId }
            val key = "$pluginId::$btnId"
            val signal = toolbarButtons[key]?.second ?: RobloxLuaDatatypes.LuaSignal()
            val runtime = PluginToolbarButtonRuntime(pluginId, pluginName, tbName, btnId, text, tooltip, icon)
            toolbarButtons[key] = runtime to signal
            host.onUpsertToolbarButton(runtime)

            val btnTbl = LuaTable()
            btnTbl.rawset("Click", signal.toLuaTable())
            btnTbl.rawset("Enabled", LuaValue.TRUE)
            btnTbl.rawset("SetActive", object : TwoArgFunction() {
              override fun call(bs: LuaValue, activeArg: LuaValue): LuaValue {
                val cur = toolbarButtons[key] ?: return LuaValue.NIL
                val updated = cur.first.copy(active = activeArg.toboolean())
                toolbarButtons[key] = updated to cur.second
                host.onUpsertToolbarButton(updated)
                return LuaValue.NIL
              }
            })
            return btnTbl
          }
        })
        return tb
      }
    })

    val createDockFn = object : VarArgFunction() {
      override fun invoke(args: Varargs): Varargs {
        val widgetIdRaw = args.optjstring(2, "Widget_${UUID.randomUUID().toString().take(6)}")
        val widgetId = "${pluginId}::$widgetIdRaw"
        val infoRaw = args.arg(3).rawget(RobloxLuaDatatypes.KEY_RAW).touserdata() as? RobloxLuaDatatypes.DockWidgetInfoData
          ?: RobloxLuaDatatypes.DockWidgetInfoData()
        val rootGui = RobloxInstance(
          id = "WIDGET_$widgetId",
          className = "DockWidgetPluginGui",
          name = widgetIdRaw,
          attributes = mapOf("Title" to widgetIdRaw, "Enabled" to infoRaw.initialEnabled.toString()),
        )
        nodeMap[rootGui.id] = rootGui
        parentMap[rootGui.id] = "__WIDGET_ROOT__"
        val runtime = PluginDockWidgetRuntime(
          widgetId = widgetId,
          pluginId = pluginId,
          pluginName = pluginName,
          title = widgetIdRaw,
          enabled = infoRaw.initialEnabled,
          initialDockState = infoRaw.initialDockState,
          floatWidthDp = infoRaw.floatWidth,
          floatHeightDp = infoRaw.floatHeight,
          rootInstance = rootGui,
        )
        widgetHosts[widgetId] = runtime
        host.onUpsertDockWidget(runtime)
        return proxyFor(rootGui.id)
      }
    }
    plg.rawset("CreateDockWidgetPluginGui", createDockFn)
    plg.rawset("CreateDockWidgetPluginGuiAsync", createDockFn)
    return plg
  }

  // ---- Instance Proxy & Tree Reflection ----
  private fun extractInstanceId(v: LuaValue): String? {
    if (!v.istable()) return null
    val raw = v.rawget(RobloxLuaDatatypes.KEY_RAW)
    return if (raw.isstring()) raw.tojstring() else null
  }

  private fun signalFor(instId: String, name: String): RobloxLuaDatatypes.LuaSignal =
    signalsMap.getOrPut(instId) { mutableMapOf() }.getOrPut(name) { RobloxLuaDatatypes.LuaSignal() }

  private fun proxyFor(instId: String): LuaTable {
    proxyCache[instId]?.let { return it }
    val tbl = LuaTable()
    tbl.rawset(RobloxLuaDatatypes.KEY_TYPE, LuaValue.valueOf("Instance"))
    tbl.rawset(RobloxLuaDatatypes.KEY_RAW, LuaValue.valueOf(instId))

    val mt = LuaTable()
    mt.rawset("__index", object : TwoArgFunction() {
      override fun call(self: LuaValue, key: LuaValue): LuaValue =
        readInstanceMember(instId, key.tojstring())
    })
    mt.rawset("__newindex", object : ThreeArgFunction() {
      override fun call(self: LuaValue, key: LuaValue, value: LuaValue): LuaValue {
        writeInstanceProperty(instId, key.tojstring(), value)
        return LuaValue.NIL
      }
    })
    mt.rawset("__eq", object : TwoArgFunction() {
      override fun call(a: LuaValue, b: LuaValue) =
        LuaBoolean.valueOf(extractInstanceId(a) == extractInstanceId(b))
    })
    mt.rawset("__tostring", object : OneArgFunction() {
      override fun call(a: LuaValue) = LuaValue.valueOf(nodeMap[instId]?.name ?: "Instance")
    })
    tbl.setmetatable(mt)
    proxyCache[instId] = tbl
    return tbl
  }

  private fun readInstanceMember(id: String, key: String): LuaValue {
    val inst = nodeMap[id] ?: return LuaValue.NIL
    val isGui = inst.className in setOf(
      "Frame", "ScrollingFrame", "CanvasGroup", "TextLabel", "TextButton", "TextBox", "ImageLabel", "ImageButton",
    )
    return when (key) {
      "Name" -> LuaValue.valueOf(inst.name)
      "ClassName" -> LuaValue.valueOf(inst.className)
      "Parent" -> parentMap[id]?.takeIf { !it.startsWith("__") }?.let { proxyFor(it) } ?: LuaValue.NIL
      "Archivable" -> LuaBoolean.valueOf(inst.attributes["Archivable"]?.toBooleanStrictOrNull() ?: true)
      "Position" ->
        if (isGui) RobloxLuaDatatypes.wrapUDim2(parseUdim2(inst.attributes["Position"], UDim2Parsed(0f, 0f, 0f, 0f)).let { UDim2(it.xScale, it.xOffset.toInt(), it.yScale, it.yOffset.toInt()) })
        else RobloxLuaDatatypes.wrapVector3(inst.position)
      "Size" ->
        if (isGui) RobloxLuaDatatypes.wrapUDim2(parseUdim2(inst.attributes["Size"], UDim2Parsed(0f, 160f, 0f, 40f)).let { UDim2(it.xScale, it.xOffset.toInt(), it.yScale, it.yOffset.toInt()) })
        else RobloxLuaDatatypes.wrapVector3(inst.size)
      "Orientation", "Rotation" -> RobloxLuaDatatypes.wrapVector3(inst.orientation)
      "CFrame" -> RobloxLuaDatatypes.wrapCFrame(RobloxLuaDatatypes.CFrameData.fromPositionAndOrientationDeg(inst.position, inst.orientation))
      "Color" -> RobloxLuaDatatypes.wrapColor3(inst.color)
      "BrickColor" -> RobloxLuaDatatypes.wrapBrickColor(BrickColor.fromName(inst.brickColorName))
      "Material" -> enumLookup("Material", inst.material.name)
      "Shape" -> enumLookup("PartType", inst.shape.name)
      "Transparency" -> LuaValue.valueOf(inst.transparency.toDouble())
      "Reflectance" -> LuaValue.valueOf(inst.reflectance.toDouble())
      "CastShadow" -> LuaBoolean.valueOf(inst.castShadow)
      "Anchored" -> LuaBoolean.valueOf(inst.anchored)
      "CanCollide" -> LuaBoolean.valueOf(inst.canCollide)
      "Locked" -> LuaBoolean.valueOf(inst.locked)
      "TopSurface" -> enumLookup("SurfaceType", inst.topSurface.name)
      "BottomSurface" -> enumLookup("SurfaceType", inst.bottomSurface.name)
      "FrontSurface" -> enumLookup("SurfaceType", inst.frontSurface.name)
      "BackSurface" -> enumLookup("SurfaceType", inst.backSurface.name)
      "LeftSurface" -> enumLookup("SurfaceType", inst.leftSurface.name)
      "RightSurface" -> enumLookup("SurfaceType", inst.rightSurface.name)
      "PrimaryPart" -> inst.attributes["PrimaryPartId"]?.let { proxyFor(it) } ?: LuaValue.NIL
      "Character" -> {
        val charId = inst.attributes["CharacterId"]
        if (charId != null && nodeMap.containsKey(charId)) {
          proxyFor(charId)
        } else {
          val ws = rootServiceIds.mapNotNull { nodeMap[it] }.firstOrNull { it.className == "Workspace" || it.name == "Workspace" }
          val byName = ws?.children?.firstOrNull { it.className == "Model" && it.name == inst.name }
          if (byName != null) proxyFor(byName.id) else LuaValue.NIL
        }
      }
      "RigType" -> enumLookup("HumanoidRigType", inst.attributes["RigType"] ?: "R6")
      // Signals
      "Changed", "ChildAdded", "ChildRemoved", "DescendantAdded",
      "MouseButton1Click", "Activated", "FocusLost",
      "Touched", "TouchEnded", "Died", "Running", "Jumping",
      "Chatted", "CharacterAdded", "CharacterRemoving" ->
        signalFor(id, key).toLuaTable()
      // Humanoid methods
      "TakeDamage" -> object : TwoArgFunction() {
        override fun call(s: LuaValue, amtArg: LuaValue): LuaValue {
          val curHum = nodeMap[id] ?: return LuaValue.NIL
          val dmg = amtArg.optdouble(0.0).toFloat()
          val maxHp = curHum.attributes["MaxHealth"]?.toFloatOrNull()?.coerceAtLeast(1f) ?: 100f
          val curHp = curHum.attributes["Health"]?.toFloatOrNull() ?: maxHp
          val nextHp = (curHp - dmg).coerceIn(0f, maxHp)
          val hpStr = if (kotlin.math.abs(nextHp - nextHp.toInt()) < 1e-4f) nextHp.toInt().toString() else nextHp.toString()
          nodeMap[id] = curHum.copy(attributes = curHum.attributes + ("Health" to hpStr))
          dirtyTree = true
          signalsMap[id]?.get("Changed")?.fire(LuaValue.valueOf("Health"))
          if (curHp > 0f && nextHp <= 0f) {
            signalsMap[id]?.get("Died")?.fire { err ->
              host.onLog("Humanoid.Died error: $err", OutputLogLevel.Error)
            }
          }
          return LuaValue.NIL
        }
      }
      // Methods
      "FindFirstChild" -> object : VarArgFunction() {
        override fun invoke(args: Varargs): LuaValue {
          val targetName = args.checkjstring(2)
          val recursive = args.optboolean(3, false)
          val found = findChildByName(id, targetName, recursive)
          return if (found != null) proxyFor(found.id) else LuaValue.NIL
        }
      }
      "WaitForChild" -> object : VarArgFunction() {
        override fun invoke(args: Varargs): LuaValue {
          val targetName = args.checkjstring(2)
          val found = findChildByName(id, targetName, false)
          return if (found != null) proxyFor(found.id) else LuaValue.NIL
        }
      }
      "FindFirstChildOfClass", "FindFirstChildWhichIsA" -> object : VarArgFunction() {
        override fun invoke(args: Varargs): LuaValue {
          val cls = args.checkjstring(2)
          val recursive = args.optboolean(3, false)
          val match = findChildByClass(id, cls, recursive)
          return if (match != null) proxyFor(match.id) else LuaValue.NIL
        }
      }
      "GetChildren" -> object : OneArgFunction() {
        override fun call(s: LuaValue): LuaValue {
          val arr = LuaTable()
          (nodeMap[id]?.children ?: emptyList()).forEachIndexed { idx, ch -> arr.rawset(idx + 1, proxyFor(ch.id)) }
          return arr
        }
      }
      "GetDescendants" -> object : OneArgFunction() {
        override fun call(s: LuaValue): LuaValue {
          val arr = LuaTable()
          val all = mutableListOf<RobloxInstance>()
          fun walk(node: RobloxInstance) {
            for (c in node.children) {
              all.add(c)
              walk(c)
            }
          }
          nodeMap[id]?.let(::walk)
          all.forEachIndexed { idx, ch -> arr.rawset(idx + 1, proxyFor(ch.id)) }
          return arr
        }
      }
      "IsA" -> object : TwoArgFunction() {
        override fun call(s: LuaValue, cls: LuaValue) = LuaBoolean.valueOf(isInstanceClassMatch(inst, cls.checkjstring()))
      }
      "Clone" -> object : OneArgFunction() {
        override fun call(s: LuaValue): LuaValue {
          val copy = (nodeMap[id] ?: inst).deepCopyWithNewIds()
          fun reg(n: RobloxInstance, p: String?) {
            nodeMap[n.id] = n
            parentMap[n.id] = p
            n.children.forEach { reg(it, n.id) }
          }
          reg(copy, null)
          return proxyFor(copy.id)
        }
      }
      "Destroy" -> object : OneArgFunction() {
        override fun call(s: LuaValue): LuaValue {
          setParentInternal(id, null)
          return LuaValue.NIL
        }
      }
      "ClearAllChildren" -> object : OneArgFunction() {
        override fun call(s: LuaValue): LuaValue {
          val cur = nodeMap[id] ?: return LuaValue.NIL
          cur.children.forEach { setParentInternal(it.id, null) }
          return LuaValue.NIL
        }
      }
      "GetAttribute" -> object : TwoArgFunction() {
        override fun call(s: LuaValue, attrName: LuaValue): LuaValue {
          val v = inst.attributes[attrName.checkjstring()] ?: return LuaValue.NIL
          return parseAttributeLuaValue(v)
        }
      }
      "SetAttribute" -> object : ThreeArgFunction() {
        override fun call(s: LuaValue, attrName: LuaValue, valArg: LuaValue): LuaValue {
          val cur = nodeMap[id] ?: return LuaValue.NIL
          val k = attrName.checkjstring()
          nodeMap[id] =
            if (valArg.isnil()) cur.copy(attributes = cur.attributes - k)
            else cur.copy(attributes = cur.attributes + (k to serializeLuaAttr(valArg)))
          dirtyTree = true
          return LuaValue.NIL
        }
      }
      "GetPropertyChangedSignal" -> object : TwoArgFunction() {
        override fun call(s: LuaValue, propName: LuaValue) =
          signalFor(id, "PropChanged:${propName.checkjstring()}").toLuaTable()
      }
      "GetPivot" -> object : OneArgFunction() {
        override fun call(s: LuaValue) =
          RobloxLuaDatatypes.wrapCFrame(RobloxLuaDatatypes.CFrameData.fromPositionAndOrientationDeg(inst.position, inst.orientation))
      }
      "PivotTo" -> object : TwoArgFunction() {
        override fun call(s: LuaValue, cfArg: LuaValue): LuaValue {
          val cf = RobloxLuaDatatypes.extractCFrame(cfArg) ?: return LuaValue.NIL
          val cur = nodeMap[id] ?: return LuaValue.NIL
          nodeMap[id] = cur.copy(position = cf.pos, orientation = cf.toOrientationDeg())
          dirtyTree = true
          return LuaValue.NIL
        }
      }
      "GetFullName" -> object : OneArgFunction() {
        override fun call(s: LuaValue) = LuaValue.valueOf(buildFullName(id))
      }
      else -> {
        val attrVal = inst.attributes[key]
        if (attrVal != null) {
          if (key in setOf("Source", "Text", "PlaceholderText", "Title", "Texture", "SoundId", "Image", "ActionText", "ObjectText")) {
            LuaValue.valueOf(attrVal)
          } else {
            parseAttributeLuaValue(attrVal)
          }
        } else {
          // Child lookup by name (standard Roblox dot indexing: workspace.SpawnLocation)
          val child = inst.children.firstOrNull { it.name == key }
          if (child != null) proxyFor(child.id) else LuaValue.NIL
        }
      }
    }
  }

  private fun writeInstanceProperty(id: String, key: String, value: LuaValue) {
    val cur = nodeMap[id] ?: return
    val isGui = cur.className in setOf(
      "Frame", "ScrollingFrame", "CanvasGroup", "TextLabel", "TextButton", "TextBox", "ImageLabel", "ImageButton",
    )
    when (key) {
      "Name" -> {
        nodeMap[id] = cur.copy(name = value.tojstring())
        dirtyTree = true
      }
      "Parent" -> {
        val targetParentId = extractInstanceId(value)
        setParentInternal(id, targetParentId)
      }
      "Position" -> {
        if (isGui) {
          val u = RobloxLuaDatatypes.extractUDim2(value)
          val str = u?.formatted() ?: value.tojstring()
          nodeMap[id] = cur.copy(attributes = cur.attributes + ("Position" to str))
        } else {
          RobloxLuaDatatypes.extractVector3(value)?.let { v ->
            nodeMap[id] = cur.copy(position = v)
          }
        }
        dirtyTree = true
      }
      "Size" -> {
        if (isGui) {
          val u = RobloxLuaDatatypes.extractUDim2(value)
          val str = u?.formatted() ?: value.tojstring()
          nodeMap[id] = cur.copy(attributes = cur.attributes + ("Size" to str))
        } else {
          RobloxLuaDatatypes.extractVector3(value)?.let { v ->
            nodeMap[id] = cur.copy(size = v)
          }
        }
        dirtyTree = true
      }
      "Orientation", "Rotation" -> {
        RobloxLuaDatatypes.extractVector3(value)?.let { v ->
          nodeMap[id] = cur.copy(orientation = v)
          dirtyTree = true
        }
      }
      "CFrame" -> {
        RobloxLuaDatatypes.extractCFrame(value)?.let { cf ->
          nodeMap[id] = cur.copy(position = cf.pos, orientation = cf.toOrientationDeg())
          dirtyTree = true
        }
      }
      "Color" -> {
        RobloxLuaDatatypes.extractColor3(value)?.let { c ->
          if (isGui || cur.className == "UIStroke" || cur.className == "UIGradient") {
            val (r, g, b) = c.toRgbTriple()
            nodeMap[id] = cur.copy(attributes = cur.attributes + ("Color" to "$r, $g, $b"))
          } else {
            val bc = BrickColor.nearest(c)
            nodeMap[id] = cur.copy(color = c, brickColorName = bc.name)
          }
          dirtyTree = true
        }
      }
      "BrickColor" -> {
        val bc = RobloxLuaDatatypes.extractBrickColor(value) ?: BrickColor.fromName(value.tojstring())
        nodeMap[id] = cur.copy(color = bc.color3, brickColorName = bc.name)
        dirtyTree = true
      }
      "Material" -> {
        val matName = if (value.istable()) value.get("Name").tojstring() else value.tojstring()
        nodeMap[id] = cur.copy(material = RobloxMaterial.fromName(matName))
        dirtyTree = true
      }
      "Shape" -> {
        val shapeName = if (value.istable()) value.get("Name").tojstring() else value.tojstring()
        val parsed = PartType.entries.firstOrNull { it.name.equals(shapeName, true) } ?: PartType.Block
        nodeMap[id] = cur.copy(shape = parsed)
        dirtyTree = true
      }
      "Transparency" -> { nodeMap[id] = cur.copy(transparency = value.tofloat().coerceIn(0f, 1f)); dirtyTree = true }
      "Reflectance" -> { nodeMap[id] = cur.copy(reflectance = value.tofloat().coerceIn(0f, 1f)); dirtyTree = true }
      "CastShadow" -> { nodeMap[id] = cur.copy(castShadow = value.toboolean()); dirtyTree = true }
      "Anchored" -> { nodeMap[id] = cur.copy(anchored = value.toboolean()); dirtyTree = true }
      "CanCollide" -> { nodeMap[id] = cur.copy(canCollide = value.toboolean()); dirtyTree = true }
      "Locked" -> { nodeMap[id] = cur.copy(locked = value.toboolean()); dirtyTree = true }
      "TopSurface" -> { nodeMap[id] = cur.copy(topSurface = parseSurface(value)); dirtyTree = true }
      "BottomSurface" -> { nodeMap[id] = cur.copy(bottomSurface = parseSurface(value)); dirtyTree = true }
      "FrontSurface" -> { nodeMap[id] = cur.copy(frontSurface = parseSurface(value)); dirtyTree = true }
      "BackSurface" -> { nodeMap[id] = cur.copy(backSurface = parseSurface(value)); dirtyTree = true }
      "LeftSurface" -> { nodeMap[id] = cur.copy(leftSurface = parseSurface(value)); dirtyTree = true }
      "RightSurface" -> { nodeMap[id] = cur.copy(rightSurface = parseSurface(value)); dirtyTree = true }
      "Health" -> {
        if (cur.className == "Humanoid") {
          val maxHp = cur.attributes["MaxHealth"]?.toFloatOrNull()?.coerceAtLeast(1f) ?: 100f
          val prevHp = cur.attributes["Health"]?.toFloatOrNull() ?: maxHp
          val nextHp = value.tofloat().coerceIn(0f, maxHp)
          val hpStr = if (kotlin.math.abs(nextHp - nextHp.toInt()) < 1e-4f) nextHp.toInt().toString() else nextHp.toString()
          nodeMap[id] = cur.copy(attributes = cur.attributes + ("Health" to hpStr))
          dirtyTree = true
          if (prevHp > 0f && nextHp <= 0f) {
            signalsMap[id]?.get("Died")?.fire { err ->
              host.onLog("Humanoid.Died error: $err", OutputLogLevel.Error)
            }
          }
        } else {
          nodeMap[id] = cur.copy(attributes = cur.attributes + (key to serializeLuaAttr(value)))
          dirtyTree = true
        }
      }
      else -> {
        val serialized = serializeLuaAttr(value)
        nodeMap[id] = cur.copy(attributes = cur.attributes + (key to serialized))
        dirtyTree = true
      }
    }
    signalsMap[id]?.get("Changed")?.fire(LuaValue.valueOf(key))
    signalsMap[id]?.get("PropChanged:$key")?.fire()
  }

  private fun setParentInternal(childId: String, newParentId: String?) {
    val oldParentId = parentMap[childId]
    if (oldParentId == newParentId) return
    val child = nodeMap[childId] ?: return
    if (oldParentId != null && nodeMap.containsKey(oldParentId)) {
      val oldP = nodeMap[oldParentId]!!
      nodeMap[oldParentId] = oldP.copy(children = oldP.children.filterNot { it.id == childId })
      signalsMap[oldParentId]?.get("ChildRemoved")?.fire(proxyFor(childId))
    }
    parentMap[childId] = newParentId
    if (newParentId != null && nodeMap.containsKey(newParentId)) {
      val newP = nodeMap[newParentId]!!
      nodeMap[newParentId] = newP.copy(children = newP.children + child)
      signalsMap[newParentId]?.get("ChildAdded")?.fire(proxyFor(childId))
    }
    dirtyTree = true
  }

  private fun findChildByName(parentId: String, name: String, recursive: Boolean): RobloxInstance? {
    val parent = nodeMap[parentId] ?: return null
    for (c in parent.children) {
      val liveC = nodeMap[c.id] ?: c
      if (liveC.name == name) return liveC
      if (recursive) {
        val nested = findChildByName(liveC.id, name, true)
        if (nested != null) return nested
      }
    }
    return null
  }

  private fun findChildByClass(parentId: String, cls: String, recursive: Boolean): RobloxInstance? {
    val parent = nodeMap[parentId] ?: return null
    for (c in parent.children) {
      val liveC = nodeMap[c.id] ?: c
      if (isInstanceClassMatch(liveC, cls)) return liveC
      if (recursive) {
        val nested = findChildByClass(liveC.id, cls, true)
        if (nested != null) return nested
      }
    }
    return null
  }

  private fun isInstanceClassMatch(inst: RobloxInstance, cls: String): Boolean {
    if (inst.className == cls) return true
    return when (cls) {
      "BasePart" -> inst.isBasePart
      "PVInstance" -> inst.isBasePart || inst.className == "Model"
      "GuiObject" -> inst.className in setOf("Frame", "ScrollingFrame", "CanvasGroup", "TextLabel", "TextButton", "TextBox", "ImageLabel", "ImageButton")
      "GuiBase2d", "LayerCollector" -> inst.className in setOf("ScreenGui", "DockWidgetPluginGui", "BillboardGui", "SurfaceGui")
      "LuaSourceContainer", "BaseScript" -> inst.className in setOf("Script", "LocalScript", "ModuleScript")
      "Instance" -> true
      else -> false
    }
  }

  private fun buildFullName(id: String): String {
    val parts = mutableListOf<String>()
    var cur: String? = id
    var guard = 0
    while (cur != null && guard++ < 64) {
      val n = nodeMap[cur] ?: break
      parts.add(0, n.name)
      cur = parentMap[cur]?.takeIf { !it.startsWith("__") }
    }
    return parts.joinToString(".")
  }

  private fun enumLookup(enumName: String, itemName: String): LuaValue =
    globals.get("Enum").get(enumName).get(itemName)

  private fun parseSurface(value: LuaValue): SurfaceType {
    val name = if (value.istable()) value.get("Name").tojstring() else value.tojstring()
    return SurfaceType.entries.firstOrNull { it.name.equals(name, true) } ?: SurfaceType.Smooth
  }

  private fun serializeLuaAttr(v: LuaValue): String {
    RobloxLuaDatatypes.extractColor3(v)?.let { c ->
      val (r, g, b) = c.toRgbTriple()
      return "$r, $g, $b"
    }
    RobloxLuaDatatypes.extractUDim2(v)?.let { return it.formatted() }
    RobloxLuaDatatypes.extractUDim(v)?.let { return "${it.scale}, ${it.offset}" }
    RobloxLuaDatatypes.extractVector2(v)?.let { return "${it.x}, ${it.y}" }
    RobloxLuaDatatypes.extractVector3(v)?.let { return it.formatted() }
    RobloxLuaDatatypes.extractBrickColor(v)?.let { return it.name }
    if (v.istable() && v.rawget(RobloxLuaDatatypes.KEY_TYPE).tojstring() == "EnumItem") {
      return v.get("Name").tojstring()
    }
    if (v.isboolean()) return v.toboolean().toString()
    return v.tojstring()
  }

  private fun parseAttributeLuaValue(raw: String): LuaValue {
    raw.toBooleanStrictOrNull()?.let { return LuaBoolean.valueOf(it) }
    raw.toDoubleOrNull()?.let { return LuaValue.valueOf(it) }
    return LuaValue.valueOf(raw)
  }

  private fun luaToJson(v: LuaValue): Any {
    return when {
      v.isnil() -> JSONObject.NULL
      v.isboolean() -> v.toboolean()
      v.isint() -> v.toint()
      v.isnumber() -> v.todouble()
      v.isstring() -> v.tojstring()
      v.istable() -> {
        val len = v.length()
        if (len > 0) {
          JSONArray().apply { for (i in 1..len) put(luaToJson(v.rawget(i))) }
        } else {
          val tbl = v.checktable()
          JSONObject().apply { for (k in tbl.keys()) put(k.tojstring(), luaToJson(tbl.rawget(k))) }
        }
      }
      else -> v.tojstring()
    }
  }

  private fun jsonObjToLua(obj: JSONObject): LuaTable {
    val tbl = LuaTable()
    for (key in obj.keys()) {
      tbl.rawset(key, jsonAnyToLua(obj.get(key)))
    }
    return tbl
  }

  private fun jsonArrayToLua(arr: JSONArray): LuaTable {
    val tbl = LuaTable()
    for (i in 0 until arr.length()) {
      tbl.rawset(i + 1, jsonAnyToLua(arr.get(i)))
    }
    return tbl
  }

  private fun jsonAnyToLua(v: Any?): LuaValue =
    when (v) {
      null, JSONObject.NULL -> LuaValue.NIL
      is Boolean -> LuaBoolean.valueOf(v)
      is Int -> LuaValue.valueOf(v)
      is Long -> LuaValue.valueOf(v.toDouble())
      is Double -> LuaValue.valueOf(v)
      is String -> LuaValue.valueOf(v)
      is JSONObject -> jsonObjToLua(v)
      is JSONArray -> jsonArrayToLua(v)
      else -> LuaValue.valueOf(v.toString())
    }
}
