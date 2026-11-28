package com.example.engine.luau

/**
 * Translates Luau syntax features into standard Lua 5.2 source compatible with LuaJ:
 * - Preserves strings and comments (long brackets, quotes, backtick literals)
 * - Strips `type` / `export type` declarations, type casts (`:: Type`), generics (`<T>`),
 *   parameter/local variable `: Type` annotations, and function return `: Type` annotations
 * - Expands compound assignments (`+=`, `-=`, `*=`, `/=`, `%=`, `^=`, `..=`)
 * - Translates `continue` inside `for`/`while`/`repeat` loops using Lua 5.2 `goto ::label::`
 * - Normalizes Luau numeric underscores (`1_000`) and binary literals (`0b1010`)
 */
object LuauPreprocessor {

  private sealed class Token(val text: String) {
    class Word(text: String) : Token(text)
    class Number(text: String) : Token(text)
    class Str(text: String) : Token(text)
    class Comment(text: String) : Token(text)
    class Symbol(text: String) : Token(text)
    class Space(text: String) : Token(text)
  }

  private data class BlockEntry(
    val kind: String, // "for", "while", "repeat", "function", "if", "do"
    val continueLabel: String? = null,
    var continueUsed: Boolean = false,
  )

  fun preprocess(source: String): String {
    if (source.isBlank()) return source
    val tokens = tokenize(source)
    val noTypes = stripTypesAndNormalize(tokens)
    val withCompound = expandCompoundAssignments(noTypes)
    val withContinue = translateContinue(withCompound)
    return withContinue.joinToString("") { it.text }
  }

  private fun tokenize(src: String): List<Token> {
    val out = mutableListOf<Token>()
    var i = 0
    val n = src.length
    while (i < n) {
      val ch = src[i]
      // Whitespace
      if (ch.isWhitespace()) {
        val start = i
        while (i < n && src[i].isWhitespace()) i++
        out.add(Token.Space(src.substring(start, i)))
        continue
      }
      // Comment
      if (ch == '-' && i + 1 < n && src[i + 1] == '-') {
        val start = i
        i += 2
        val eqCount = matchLongBracketOpen(src, i)
        if (eqCount >= 0) {
          i += eqCount + 2
          i = skipLongBracketClose(src, i, eqCount)
        } else {
          while (i < n && src[i] != '\n') i++
        }
        out.add(Token.Comment(src.substring(start, i)))
        continue
      }
      // Long bracket string [[...]] or [=[...]=]
      if (ch == '[') {
        val eqCount = matchLongBracketOpen(src, i)
        if (eqCount >= 0) {
          val start = i
          i += eqCount + 2
          i = skipLongBracketClose(src, i, eqCount)
          out.add(Token.Str(src.substring(start, i)))
          continue
        }
      }
      // Quoted string
      if (ch == '"' || ch == '\'' || ch == '`') {
        val quote = ch
        val start = i
        i++
        while (i < n) {
          val c = src[i]
          if (c == '\\' && i + 1 < n) {
            i += 2
          } else if (c == quote) {
            i++
            break
          } else {
            i++
          }
        }
        val raw = src.substring(start, i)
        val normalized =
          if (quote == '`') {
            // Convert simple Luau backtick string to double-quoted string
            val inner = raw.drop(1).dropLast(if (raw.endsWith('`') && raw.length >= 2) 1 else 0)
            "\"" + inner.replace("\\", "\\\\").replace("\"", "\\\"") + "\""
          } else {
            raw
          }
        out.add(Token.Str(normalized))
        continue
      }
      // Number
      if (ch.isDigit() || (ch == '.' && i + 1 < n && src[i + 1].isDigit())) {
        val start = i
        if (ch == '0' && i + 1 < n && (src[i + 1] == 'x' || src[i + 1] == 'X')) {
          i += 2
          while (i < n && (src[i].isLetterOrDigit() || src[i] == '_')) i++
          val raw = src.substring(start, i).replace("_", "")
          out.add(Token.Number(raw))
          continue
        }
        if (ch == '0' && i + 1 < n && (src[i + 1] == 'b' || src[i + 1] == 'B')) {
          i += 2
          while (i < n && (src[i] == '0' || src[i] == '1' || src[i] == '_')) i++
          val bin = src.substring(start + 2, i).replace("_", "")
          val dec = bin.toLongOrNull(2)?.toString() ?: "0"
          out.add(Token.Number(dec))
          continue
        }
        while (i < n && (src[i].isDigit() || src[i] == '_')) i++
        if (i < n && src[i] == '.' && !(i + 1 < n && src[i + 1] == '.')) {
          i++
          while (i < n && (src[i].isDigit() || src[i] == '_')) i++
        }
        if (i < n && (src[i] == 'e' || src[i] == 'E')) {
          i++
          if (i < n && (src[i] == '+' || src[i] == '-')) i++
          while (i < n && (src[i].isDigit() || src[i] == '_')) i++
        }
        out.add(Token.Number(src.substring(start, i).replace("_", "")))
        continue
      }
      // Identifier / keyword
      if (ch.isLetter() || ch == '_') {
        val start = i
        while (i < n && (src[i].isLetterOrDigit() || src[i] == '_')) i++
        out.add(Token.Word(src.substring(start, i)))
        continue
      }
      // Multi-char symbols
      val sym =
        when {
          src.startsWith("..=", i) -> { i += 3; "..=" }
          src.startsWith("//=", i) -> { i += 3; "//=" }
          src.startsWith("...", i) -> { i += 3; "..." }
          src.startsWith("..", i) -> { i += 2; ".." }
          src.startsWith("//", i) -> { i += 2; "//" }
          src.startsWith("::", i) -> { i += 2; "::" }
          src.startsWith("->", i) -> { i += 2; "->" }
          src.startsWith("+=", i) -> { i += 2; "+=" }
          src.startsWith("-=", i) -> { i += 2; "-=" }
          src.startsWith("*=", i) -> { i += 2; "*=" }
          src.startsWith("/=", i) -> { i += 2; "/=" }
          src.startsWith("%=", i) -> { i += 2; "%=" }
          src.startsWith("^=", i) -> { i += 2; "^=" }
          src.startsWith("==", i) -> { i += 2; "==" }
          src.startsWith("~=", i) -> { i += 2; "~=" }
          src.startsWith("<=", i) -> { i += 2; "<=" }
          src.startsWith(">=", i) -> { i += 2; ">=" }
          else -> { i++; ch.toString() }
        }
      out.add(Token.Symbol(sym))
    }
    return out
  }

  private fun matchLongBracketOpen(src: String, pos: Int): Int {
    if (pos >= src.length || src[pos] != '[') return -1
    var k = pos + 1
    var eq = 0
    while (k < src.length && src[k] == '=') {
      eq++
      k++
    }
    return if (k < src.length && src[k] == '[') eq else -1
  }

  private fun skipLongBracketClose(src: String, startPos: Int, eqCount: Int): Int {
    var i = startPos
    val n = src.length
    while (i < n) {
      if (src[i] == ']') {
        var k = i + 1
        var eq = 0
        while (k < n && src[k] == '=' && eq < eqCount) {
          eq++
          k++
        }
        if (eq == eqCount && k < n && src[k] == ']') {
          return k + 1
        }
      }
      i++
    }
    return n
  }

  private fun stripTypesAndNormalize(tokens: List<Token>): List<Token> {
    val out = mutableListOf<Token>()
    var i = 0
    val n = tokens.size

    fun nextSig(idx: Int): Int {
      var k = idx
      while (k < n && (tokens[k] is Token.Space || tokens[k] is Token.Comment)) k++
      return k
    }

    fun prevSigToken(): Token? {
      for (k in out.indices.reversed()) {
        val t = out[k]
        if (t !is Token.Space && t !is Token.Comment) return t
      }
      return null
    }

    while (i < n) {
      val t = tokens[i]

      // 1. Handle `export type ... = ...` or statement-level `type Foo = ...`
      if (t is Token.Word && t.text == "export") {
        val after = nextSig(i + 1)
        if (after < n && tokens[after] is Token.Word && tokens[after].text == "type") {
          val afterType = nextSig(after + 1)
          if (afterType < n && tokens[afterType] is Token.Word) {
            i = skipTypeAliasDeclaration(tokens, afterType + 1)
            continue
          }
        }
      }
      if (t is Token.Word && t.text == "type") {
        val prev = prevSigToken()
        val atStmtStart =
          prev == null ||
            prev.text in setOf(";", "then", "do", "else", "repeat", "end") ||
            isPrecededByNewline(out)
        val after = nextSig(i + 1)
        if (atStmtStart && after < n && tokens[after] is Token.Word) {
          // Verify `type Name<...> = ...` (not a variable named `type = ...` though `type Foo =` has a Word then `<` or `=`)
          val afterName = nextSig(after + 1)
          if (afterName < n && (tokens[afterName].text == "=" || tokens[afterName].text == "<")) {
            i = skipTypeAliasDeclaration(tokens, after + 1)
            continue
          }
        }
      }

      // 2. Type cast `expr :: Type`
      if (t is Token.Symbol && t.text == "::") {
        // Distinguish Lua 5.2 goto label `::name::` from Luau type cast `expr :: Type`
        val after = nextSig(i + 1)
        val after2 = if (after < n) nextSig(after + 1) else n
        val isGotoLabel = after < n && tokens[after] is Token.Word && after2 < n && tokens[after2].text == "::"
        if (!isGotoLabel) {
          i = skipTypeExpr(tokens, i + 1, stopWords = emptySet(), stopSymbols = setOf(",", ")", "]", "}", ";", "=", "+", "-", "*", "/", "%", "^", "..", "==", "~=", "<", ">", "<=", ">="))
          continue
        }
      }

      // 3. `local x: Type, y: Type = ...`
      if (t is Token.Word && t.text == "local") {
        out.add(t)
        i++
        val ns = nextSig(i)
        if (ns < n && tokens[ns] is Token.Word && tokens[ns].text == "function") {
          // Handled by function branch below
          continue
        }
        // Parse local variable list `a: T, b: U` up to `=` or statement end
        while (i < n) {
          val cur = tokens[i]
          if (cur is Token.Space || cur is Token.Comment) {
            out.add(cur)
            i++
            continue
          }
          if (cur is Token.Word) {
            out.add(cur)
            i++
            val col = nextSig(i)
            if (col < n && tokens[col] is Token.Symbol && tokens[col].text == ":") {
              i = skipTypeExpr(
                tokens,
                col + 1,
                stopWords = setOf("in", "do", "then", "else", "elseif", "end", "until", "local", "function", "return", "for", "while", "if", "repeat"),
                stopSymbols = setOf(",", "=", ";"),
              )
              continue
            }
            val next = nextSig(i)
            if (next < n && tokens[next].text == ",") {
              // copy spaces/comments + comma
              while (i <= next) {
                out.add(tokens[i])
                i++
              }
              continue
            }
            break
          }
          break
        }
        continue
      }

      // 4. `function name<T>(a: Type, b: Type): ReturnType`
      if (t is Token.Word && t.text == "function") {
        out.add(t)
        i++
        // Copy function name tokens (`a.b:c`) until `(` or `<`
        while (i < n) {
          val cur = tokens[i]
          if (cur.text == "(") break
          if (cur.text == "<") {
            i = skipAngleBrackets(tokens, i)
            continue
          }
          out.add(cur)
          i++
        }
        if (i < n && tokens[i].text == "(") {
          out.add(tokens[i]) // '('
          i++
          var parenDepth = 1
          while (i < n && parenDepth > 0) {
            val cur = tokens[i]
            if (cur.text == "(") {
              parenDepth++
              out.add(cur)
              i++
            } else if (cur.text == ")") {
              parenDepth--
              out.add(cur)
              i++
              if (parenDepth == 0) break
            } else if (cur.text == ":" && parenDepth == 1) {
              i = skipTypeExpr(tokens, i + 1, stopWords = emptySet(), stopSymbols = setOf(",", ")"))
            } else {
              out.add(cur)
              i++
            }
          }
          // Check for return type `: Type` or `: (Type, Type)`
          val afterParen = nextSig(i)
          if (afterParen < n && tokens[afterParen].text == ":") {
            i = skipTypeExpr(
              tokens,
              afterParen + 1,
              stopWords = setOf("local", "function", "return", "if", "for", "while", "repeat", "do", "end", "else", "elseif", "until"),
              stopSymbols = setOf(",", ")", ";", "="),
            )
          }
        }
        continue
      }

      out.add(t)
      i++
    }
    return out
  }

  private fun isPrecededByNewline(out: List<Token>): Boolean {
    for (k in out.indices.reversed()) {
      val t = out[k]
      if (t is Token.Space) {
        if (t.text.contains('\n')) return true
      } else if (t is Token.Comment) {
        if (t.text.contains('\n')) return true
      } else {
        return false
      }
    }
    return true
  }

  private fun skipAngleBrackets(tokens: List<Token>, startIdx: Int): Int {
    var i = startIdx
    var depth = 0
    while (i < tokens.size) {
      val s = tokens[i].text
      if (s == "<") depth++
      else if (s == ">") {
        depth--
        if (depth <= 0) return i + 1
      }
      i++
    }
    return i
  }

  private fun skipTypeAliasDeclaration(tokens: List<Token>, startIdx: Int): Int {
    var i = startIdx
    val n = tokens.size
    if (i < n && tokens[i].text == "<") {
      i = skipAngleBrackets(tokens, i)
    }
    while (i < n && tokens[i].text != "=") i++
    if (i < n && tokens[i].text == "=") i++
    return skipTypeExpr(
      tokens,
      i,
      stopWords = setOf("local", "function", "export", "type", "return", "if", "for", "while", "repeat", "do", "end", "else", "elseif", "until"),
      stopSymbols = setOf(";"),
      stopOnNewlineAtTopLevel = true,
    )
  }

  private fun skipTypeExpr(
    tokens: List<Token>,
    startIdx: Int,
    stopWords: Set<String>,
    stopSymbols: Set<String>,
    stopOnNewlineAtTopLevel: Boolean = false,
  ): Int {
    var i = startIdx
    val n = tokens.size
    var paren = 0
    var brace = 0
    var bracket = 0
    var angle = 0
    var seenToken = false
    var expectContAfterArrowOrPipe = false

    while (i < n) {
      val t = tokens[i]
      val txt = t.text
      if (t is Token.Space) {
        if (stopOnNewlineAtTopLevel && seenToken && !expectContAfterArrowOrPipe &&
          paren == 0 && brace == 0 && bracket == 0 && angle == 0 && txt.contains('\n')
        ) {
          // Check if next non-space token starts with `|` or `&` or `->`
          var k = i + 1
          while (k < n && (tokens[k] is Token.Space || tokens[k] is Token.Comment)) k++
          val nextTxt = if (k < n) tokens[k].text else ""
          if (nextTxt !in setOf("|", "&", "->")) {
            return i
          }
        }
        i++
        continue
      }
      if (t is Token.Comment) {
        i++
        continue
      }

      if (paren == 0 && brace == 0 && bracket == 0 && angle == 0) {
        if (txt in stopSymbols) return i
        if (t is Token.Word && txt in stopWords) return i
        if (stopOnNewlineAtTopLevel && seenToken && !expectContAfterArrowOrPipe && t is Token.Word) {
          // Two words in a row without `.`, `:`, `<`, `|`, `&`, `->` means type finished on same line
          val prevNonSpace = (i - 1 downTo startIdx).firstOrNull { tokens[it] !is Token.Space && tokens[it] !is Token.Comment }
          val prevTxt = prevNonSpace?.let { tokens[it].text } ?: ""
          if (prevTxt !in setOf(".", ":", "|", "&", "->", "typeof") &&
            txt !in setOf("or", "and")
          ) {
            return i
          }
        }
      }

      seenToken = true
      expectContAfterArrowOrPipe = txt in setOf("->", "|", "&", ".", ":")

      when (txt) {
        "(" -> paren++
        ")" -> if (paren > 0) paren-- else return i
        "{" -> brace++
        "}" -> if (brace > 0) brace-- else return i
        "[" -> bracket++
        "]" -> if (bracket > 0) bracket-- else return i
        "<" -> angle++
        ">" -> if (angle > 0) angle--
      }
      i++
    }
    return i
  }

  private fun expandCompoundAssignments(tokens: List<Token>): List<Token> {
    val compoundOps =
      mapOf(
        "+=" to "+",
        "-=" to "-",
        "*=" to "*",
        "/=" to "/",
        "%=" to "%",
        "^=" to "^",
        "..=" to "..",
      )
    val out = mutableListOf<Token>()
    var i = 0
    val n = tokens.size
    while (i < n) {
      val t = tokens[i]
      val op = if (t is Token.Symbol) compoundOps[t.text] else null
      if (op != null) {
        // Walk backwards in `out` to capture LHS expression (`a`, `a.b`, `a[k]`, `a[k].c`)
        var trimEnd = out.size
        while (trimEnd > 0 && out[trimEnd - 1] is Token.Space) trimEnd--
        val lhsStart = findLhsStart(out, trimEnd)
        if (lhsStart < trimEnd) {
          val lhsTokens = out.subList(lhsStart, trimEnd).toList()
          // Keep `lhs` and spaces, emit `= lhs op (` ... `)` until end of expression
          out.add(Token.Symbol("="))
          out.add(Token.Space(" "))
          out.addAll(lhsTokens)
          out.add(Token.Space(" "))
          out.add(Token.Symbol(op))
          out.add(Token.Space(" "))
          out.add(Token.Symbol("("))
          i++
          // Collect RHS until newline at depth 0 or `;` or keyword statement terminator
          var paren = 0
          var brace = 0
          var bracket = 0
          while (i < n) {
            val cur = tokens[i]
            val txt = cur.text
            if (paren == 0 && brace == 0 && bracket == 0) {
              if (cur is Token.Space && txt.contains('\n')) break
              if (txt == ";") break
              if (cur is Token.Word && txt in setOf("end", "else", "elseif", "until")) break
            }
            when (txt) {
              "(" -> paren++
              ")" -> if (paren > 0) paren--
              "{" -> brace++
              "}" -> if (brace > 0) brace--
              "[" -> bracket++
              "]" -> if (bracket > 0) bracket--
            }
            out.add(cur)
            i++
          }
          out.add(Token.Symbol(")"))
          continue
        }
      }
      out.add(t)
      i++
    }
    return out
  }

  private fun findLhsStart(list: List<Token>, endExclusive: Int): Int {
    var idx = endExclusive - 1
    var bracket = 0
    var paren = 0
    while (idx >= 0) {
      val t = list[idx]
      val txt = t.text
      if (t is Token.Space) {
        if (bracket == 0 && paren == 0) break
        idx--
        continue
      }
      when (txt) {
        "]" -> bracket++
        "[" -> if (bracket > 0) bracket-- else return idx + 1
        ")" -> paren++
        "(" -> if (paren > 0) paren-- else return idx + 1
        else -> {
          if (bracket == 0 && paren == 0) {
            if (t !is Token.Word && txt != "." && txt != ":") {
              return idx + 1
            }
          }
        }
      }
      idx--
    }
    return (idx + 1).coerceAtLeast(0)
  }

  private fun translateContinue(tokens: List<Token>): List<Token> {
    val stack = mutableListOf<BlockEntry>()
    val out = mutableListOf<Token>()
    var labelCounter = 0
    val n = tokens.size
    var i = 0

    fun prevSig(idx: Int): Token? {
      var k = idx - 1
      while (k >= 0 && (tokens[k] is Token.Space || tokens[k] is Token.Comment)) k--
      return if (k >= 0) tokens[k] else null
    }

    while (i < n) {
      val t = tokens[i]
      val prev = prevSig(i)
      val isMemberAccess = prev != null && (prev.text == "." || prev.text == ":")
      if (t is Token.Word && !isMemberAccess) {
        when (t.text) {
          "for", "while" -> {
            val lbl = "__luau_cont_${++labelCounter}"
            stack.add(BlockEntry(t.text, continueLabel = lbl))
            out.add(t)
            i++
            continue
          }
          "repeat" -> {
            val lbl = "__luau_cont_${++labelCounter}"
            stack.add(BlockEntry("repeat", continueLabel = lbl))
            out.add(t)
            i++
            continue
          }
          "if", "function" -> {
            stack.add(BlockEntry(t.text))
            out.add(t)
            i++
            continue
          }
          "do" -> {
            // `do` belongs to an enclosing `for` or `while` if that top block hasn't seen its body yet,
            // or starts a standalone `do ... end` block.
            val top = stack.lastOrNull()
            if (top != null && (top.kind == "for" || top.kind == "while") && !hasBlockMarker(out, top.kind)) {
              out.add(t)
            } else {
              stack.add(BlockEntry("do"))
              out.add(t)
            }
            i++
            continue
          }
          "continue" -> {
            val loop = stack.lastOrNull { it.continueLabel != null }
            if (loop != null) {
              loop.continueUsed = true
              out.add(Token.Word("goto"))
              out.add(Token.Space(" "))
              out.add(Token.Word(loop.continueLabel!!))
              i++
              continue
            }
          }
          "until" -> {
            val popped = if (stack.lastOrNull()?.kind == "repeat") stack.removeAt(stack.lastIndex) else null
            if (popped != null && popped.continueUsed && popped.continueLabel != null) {
              out.add(Token.Symbol("::"))
              out.add(Token.Word(popped.continueLabel))
              out.add(Token.Symbol("::"))
              out.add(Token.Space(" "))
            }
            out.add(t)
            i++
            continue
          }
          "end" -> {
            val popped = if (stack.isNotEmpty()) stack.removeAt(stack.lastIndex) else null
            if (popped != null && popped.continueUsed && popped.continueLabel != null) {
              out.add(Token.Space(" "))
              out.add(Token.Symbol("::"))
              out.add(Token.Word(popped.continueLabel))
              out.add(Token.Symbol("::"))
              out.add(Token.Space(" "))
            }
            out.add(t)
            i++
            continue
          }
        }
      }
      out.add(t)
      i++
    }
    return out
  }

  private fun hasBlockMarker(out: List<Token>, loopKind: String): Boolean {
    // Check if the most recent `for`/`while` already passed its `do`
    for (k in out.indices.reversed()) {
      val t = out[k]
      if (t is Token.Word) {
        if (t.text == loopKind) return false
        if (t.text == "do") return true
      }
    }
    return true
  }
}
