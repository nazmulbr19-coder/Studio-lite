package com.example.engine.luau

import com.example.engine.DataModelTreeOps
import com.example.engine.OutputLogLevel
import com.example.engine.PlaceTemplateType
import com.example.engine.PlaceTemplates
import com.example.engine.RobloxInstance
import com.example.engine.RobloxMaterial
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

class LuauEngineTest {

  private class FakeHost(initialTemplate: PlaceTemplateType = PlaceTemplateType.Baseplate) : LuauEngineHost {
    var rootServices: List<RobloxInstance> = PlaceTemplates.create(initialTemplate)
    var selectionIds: Set<String> = emptySet()
    var playtesting: Boolean = false
    val waypoints = mutableListOf<String>()
    val logs = mutableListOf<Pair<String, OutputLogLevel>>()
    val toolbarButtons = mutableListOf<PluginToolbarButtonRuntime>()
    val widgets = mutableMapOf<String, PluginDockWidgetRuntime>()

    override fun getServices(): List<RobloxInstance> = rootServices

    override fun commitServices(newServices: List<RobloxInstance>) {
      rootServices = newServices
    }

    override fun getSelectedIds(): Set<String> = selectionIds

    override fun setSelectedIds(ids: Set<String>) {
      selectionIds = ids
    }

    override fun isPlaytesting(): Boolean = playtesting

    override fun onSetWaypoint(name: String) {
      waypoints.add(name)
    }

    override fun onLog(message: String, level: OutputLogLevel) {
      logs.add(message to level)
    }

    override fun onClearOutput() {
      logs.clear()
    }

    override fun onUpsertToolbarButton(button: PluginToolbarButtonRuntime) {
      toolbarButtons.removeAll { it.pluginId == button.pluginId && it.buttonId == button.buttonId }
      toolbarButtons.add(button)
    }

    override fun onUpsertDockWidget(widget: PluginDockWidgetRuntime) {
      widgets[widget.widgetId] = widget
    }
  }

  @Test
  fun preprocessorStripsTypesPreservesStringsAndTranslatesContinue() {
    val src =
      """
      export type BuildConfig = { Size: number, Tag: string }
      type CountMap = { [string]: number }
      local count: number = 1_000
      local mask = 0b1010
      local msg: string = "Hello: number += continue"
      local total: number = 0
      local function add(a: number, b: number?): number
        return (a :: number) + (b or 0)
      end
      total += add(count, mask)
      msg ..= "!"
      for i = 1, 5 do
        if i == 3 then
          continue
        end
        total += 1
      end
      return total, msg
      """.trimIndent()

    val preprocessed = LuauPreprocessor.preprocess(src)
    assertFalse(preprocessed.contains("export type"))
    assertTrue(preprocessed.contains("\"Hello: number += continue\""))
    assertTrue(preprocessed.contains("goto __luau_cont_"))

    val host = FakeHost()
    val engine = RobloxLuauEngine(host)
    val res = engine.executeCommand(src)
    assertTrue("Expected success but got ${res.exceptionOrNull()}", res.isSuccess)
    assertEquals("1014", res.getOrNull())
  }

  @Test
  fun engineCreatesAndModifiesPartWithRobloxDatatypes() {
    val host = FakeHost()
    val engine = RobloxLuauEngine(host)
    val res =
      engine.executeScript(
        """
        local ChangeHistoryService = game:GetService("ChangeHistoryService")
        local Selection = game:GetService("Selection")
        local p = Instance.new("Part", workspace)
        p.Name = "NeonBlock"
        p.Size = Vector3.new(6, 4, 8)
        p.Position = Vector3.new(10, 2, -5)
        p.Color = Color3.fromRGB(0, 255, 128)
        p.Material = Enum.Material.Neon
        p.Anchored = true
        Selection:Set({ p })
        ChangeHistoryService:SetWaypoint("Created NeonBlock")
        print("Created", p.Name, typeof(p.Position), typeof(Enum.Material.Neon))
        """.trimIndent(),
        chunkName = "BuildScript",
      )

    assertTrue("Script failed: ${res.exceptionOrNull()} | logs=${host.logs}", res.isSuccess)
    val ws = DataModelTreeOps.findService(host.rootServices, "Workspace")
    assertNotNull(ws)
    val created = ws!!.children.firstOrNull { it.name == "NeonBlock" }
    assertNotNull(created)
    assertEquals(6f, created!!.size.x, 0.001f)
    assertEquals(10f, created.position.x, 0.001f)
    assertEquals(RobloxMaterial.Neon, created.material)
    assertTrue(created.anchored)
    assertTrue(created.id in host.selectionIds)
    assertTrue("Expected SetWaypoint", host.waypoints.contains("Created NeonBlock"))
    assertTrue(host.logs.any { it.first.contains("Created NeonBlock Vector3 EnumItem") })
  }

  @Test
  fun engineSupportsRequireModuleScriptAndPluginToolbarAndDockWidgetGui() {
    val host = FakeHost()
    val engine = RobloxLuauEngine(host)

    val helperModule =
      RobloxInstance(
        id = "MOD_Helper",
        className = "ModuleScript",
        name = "Helper",
        attributes =
          mapOf(
            "Source" to
              """
              local M = {}
              function M.makePillar(name: string, x: number)
                local part = Instance.new("Part", workspace)
                part.Name = name
                part.Size = Vector3.new(2, 12, 2)
                part.Position = Vector3.new(x, 6, 0)
                part.BrickColor = BrickColor.new("Bright blue")
                return part
              end
              return M
              """.trimIndent()
          ),
      )

    val pluginMain =
      RobloxInstance(
        id = "SCR_PluginMain",
        className = "Script",
        name = "PluginMain",
        attributes =
          mapOf(
            "Source" to
              """
              local Helper = require(script.Parent:FindFirstChild("Helper"))
              local toolbar = plugin:CreateToolbar("Builders")
              local toggleBtn = toolbar:CreateButton("OpenBuilder", "Toggle Pillar Builder", "", "Builder")
              local info = DockWidgetPluginGuiInfo.new(Enum.InitialDockState.Float, false, false, 240, 200, 180, 160)
              local widget = plugin:CreateDockWidgetPluginGui("BuilderWidget", info)
              widget.Title = "Pillar Builder"

              local btn = Instance.new("TextButton", widget)
              btn.Name = "SpawnBtn"
              btn.Text = "Add Pillar"
              btn.Size = UDim2.new(1, -16, 0, 44)
              btn.Position = UDim2.new(0, 8, 0, 12)

              toggleBtn.Click:Connect(function()
                widget.Enabled = not widget.Enabled
              end)

              btn.MouseButton1Click:Connect(function()
                Helper.makePillar("PluginPillar", 14)
                game:GetService("ChangeHistoryService"):SetWaypoint("Plugin Pillar")
              end)
              """.trimIndent()
          ),
      )

    val pluginContainer =
      RobloxInstance(
        id = "PLG_ROOT",
        className = "Folder",
        name = "PillarPlugin",
        children = listOf(helperModule, pluginMain),
      )

    engine.mountPluginInstanceTree(
      pluginId = "PLG_TEST",
      pluginName = "PillarPlugin",
      roots = listOf(pluginContainer),
    )

    assertEquals(1, host.toolbarButtons.size)
    assertEquals("OpenBuilder", host.toolbarButtons.first().buttonId)
    val widget = host.widgets["PLG_TEST::BuilderWidget"]
    assertNotNull(widget)
    assertFalse(widget!!.enabled)

    // Click toolbar button -> opens DockWidget
    engine.fireToolbarButtonClick("PLG_TEST", "OpenBuilder")
    val openedWidget = host.widgets["PLG_TEST::BuilderWidget"]!!
    assertTrue(openedWidget.enabled)

    // Find SpawnBtn inside widget tree and fire click -> creates PluginPillar + waypoint
    val spawnBtn = openedWidget.rootInstance.children.firstOrNull { it.name == "SpawnBtn" }
    assertNotNull(spawnBtn)
    engine.fireGuiButtonClick(spawnBtn!!.id)

    val ws = DataModelTreeOps.findService(host.rootServices, "Workspace")!!
    val pillar = ws.children.firstOrNull { it.name == "PluginPillar" }
    assertNotNull("Expected PluginPillar created by widget button", pillar)
    assertEquals(12f, pillar!!.size.y, 0.001f)
    assertTrue(host.waypoints.contains("Plugin Pillar"))
  }
}
