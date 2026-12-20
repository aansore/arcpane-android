package dev.arcpane.files.editor.text

enum class SyntaxLanguage(val label: String) {
    PLAIN("Plain Text"),
    JSON("JSON"),
    XML("XML"),
    YAML("YAML"),
    KOTLIN("Kotlin"),
    JAVA("Java"),
    SHELL("Shell"),
    PROPERTIES("Properties"),
    HTML("HTML"),
    MARKDOWN("Markdown");

    companion object {
        fun detectFromFileName(name: String): SyntaxLanguage {
            val lower = name.lowercase()
            return when {
                lower.endsWith(".json") -> JSON
                lower.endsWith(".xml") -> XML
                lower.endsWith(".yaml") || lower.endsWith(".yml") -> YAML
                lower.endsWith(".kt") || lower.endsWith(".kts") -> KOTLIN
                lower.endsWith(".java") -> JAVA
                lower.endsWith(".sh") || lower.endsWith(".bash") || lower.endsWith(".zsh") -> SHELL
                lower.endsWith(".properties") || lower.endsWith(".prop") || lower.endsWith(".ini") || lower.endsWith(".conf") -> PROPERTIES
                lower.endsWith(".html") || lower.endsWith(".htm") -> HTML
                lower.endsWith(".md") || lower.endsWith(".markdown") -> MARKDOWN
                else -> PLAIN
            }
        }
    }
}

enum class TokenType {
    KEYWORD,
    STRING,
    NUMBER,
    COMMENT,
    TAG,
    KEY,
    VARIABLE,
    HEADING
}

data class TokenSpan(
    val start: Int,
    val end: Int,
    val type: TokenType
)

/**
 * Fast pure-Kotlin per-line tokenizer supporting JSON, XML, YAML, Kotlin, Java, Shell, Properties, HTML, Markdown.
 */
object SyntaxHighlighter {

    private val kotlinKeywords = setOf(
        "package", "import", "class", "interface", "object", "fun", "val", "var",
        "if", "else", "when", "for", "while", "do", "return", "break", "continue",
        "try", "catch", "finally", "throw", "true", "false", "null", "is", "in", "as",
        "private", "public", "protected", "internal", "override", "data", "sealed",
        "enum", "suspend", "inline", "companion", "this", "super", "by", "out"
    )

    private val javaKeywords = setOf(
        "package", "import", "class", "interface", "enum", "extends", "implements",
        "public", "private", "protected", "static", "final", "void", "boolean", "int",
        "long", "double", "float", "byte", "char", "short", "if", "else", "switch",
        "case", "default", "for", "while", "do", "return", "try", "catch", "finally",
        "throw", "throws", "new", "true", "false", "null", "this", "super", "instanceof"
    )

    private val shellKeywords = setOf(
        "if", "then", "else", "elif", "fi", "for", "do", "done", "while", "until",
        "case", "esac", "function", "return", "export", "local", "echo", "exit", "cd",
        "set", "unset", "source", "true", "false", "readonly"
    )

    private val jsonKeywordRegex = Regex("\\b(true|false|null)\\b")
    private val numberRegex = Regex("\\b-?\\d+(\\.\\d+)?([eE][+-]?\\d+)?[fFLl]?\\b")
    private val stringRegex = Regex("\"(?:\\\\.|[^\"\\\\])*\"|'(?:\\\\.|[^'\\\\])*'")
    private val xmlTagRegex = Regex("</?[A-Za-z_][A-Za-z0-9_.:-]*(?:\\s|/?>|(?=>))|/?>")
    private val wordRegex = Regex("\\b[A-Za-z_][A-Za-z0-9_]*\\b")
    private val shellVarRegex = Regex("\\$\\{?[A-Za-z_][A-Za-z0-9_]*\\}?")

    fun tokenizeLine(line: String, language: SyntaxLanguage): List<TokenSpan> {
        if (line.isEmpty() || language == SyntaxLanguage.PLAIN) return emptyList()
        val spans = mutableListOf<TokenSpan>()

        when (language) {
            SyntaxLanguage.JSON -> {
                for (m in Regex("\"(?:\\\\.|[^\"\\\\])*\"(?=\\s*:)").findAll(line)) {
                    spans += TokenSpan(m.range.first, m.range.last + 1, TokenType.KEY)
                }
                for (m in stringRegex.findAll(line)) {
                    if (!overlaps(spans, m.range.first, m.range.last + 1)) {
                        spans += TokenSpan(m.range.first, m.range.last + 1, TokenType.STRING)
                    }
                }
                addMatches(spans, numberRegex, line, TokenType.NUMBER)
                addMatches(spans, jsonKeywordRegex, line, TokenType.KEYWORD)
            }

            SyntaxLanguage.XML, SyntaxLanguage.HTML -> {
                addMatches(spans, Regex("<!--.*?-->"), line, TokenType.COMMENT)
                addMatches(spans, stringRegex, line, TokenType.STRING)
                addMatches(spans, xmlTagRegex, line, TokenType.TAG)
            }

            SyntaxLanguage.YAML -> {
                val hash = line.indexOf('#')
                val codePart = if (hash >= 0 && isCommentStart(line, hash)) {
                    spans += TokenSpan(hash, line.length, TokenType.COMMENT)
                    line.substring(0, hash)
                } else {
                    line
                }
                Regex("^\\s*([A-Za-z0-9_.-]+)\\s*:").find(codePart)?.groups?.get(1)?.let { g ->
                    spans += TokenSpan(g.range.first, g.range.last + 1, TokenType.KEY)
                }
                addMatches(spans, stringRegex, codePart, TokenType.STRING)
                addMatches(spans, numberRegex, codePart, TokenType.NUMBER)
                addMatches(spans, jsonKeywordRegex, codePart, TokenType.KEYWORD)
            }

            SyntaxLanguage.PROPERTIES -> {
                val trimmed = line.trimStart()
                if (trimmed.startsWith("#") || trimmed.startsWith("!")) {
                    spans += TokenSpan(0, line.length, TokenType.COMMENT)
                } else {
                    val sep = line.indexOfAny(charArrayOf('=', ':'))
                    if (sep > 0) {
                        spans += TokenSpan(0, sep, TokenType.KEY)
                        if (sep + 1 < line.length) {
                            spans += TokenSpan(sep + 1, line.length, TokenType.STRING)
                        }
                    }
                }
            }

            SyntaxLanguage.SHELL -> {
                val hash = line.indexOf('#')
                val codePart = if (hash >= 0 && isCommentStart(line, hash)) {
                    spans += TokenSpan(hash, line.length, TokenType.COMMENT)
                    line.substring(0, hash)
                } else {
                    line
                }
                addMatches(spans, stringRegex, codePart, TokenType.STRING)
                addMatches(spans, shellVarRegex, codePart, TokenType.VARIABLE)
                addKeywordMatches(spans, codePart, shellKeywords)
            }

            SyntaxLanguage.KOTLIN, SyntaxLanguage.JAVA -> {
                val keywords = if (language == SyntaxLanguage.KOTLIN) kotlinKeywords else javaKeywords
                val lineComment = findLineComment(line)
                val codePart = if (lineComment >= 0) {
                    spans += TokenSpan(lineComment, line.length, TokenType.COMMENT)
                    line.substring(0, lineComment)
                } else {
                    line
                }
                addMatches(spans, stringRegex, codePart, TokenType.STRING)
                addMatches(spans, numberRegex, codePart, TokenType.NUMBER)
                addKeywordMatches(spans, codePart, keywords)
            }

            SyntaxLanguage.MARKDOWN -> {
                val trimmed = line.trimStart()
                if (trimmed.startsWith("#")) {
                    spans += TokenSpan(0, line.length, TokenType.HEADING)
                } else {
                    addMatches(spans, Regex("`[^`]+`"), line, TokenType.STRING)
                    addMatches(spans, Regex("\\*\\*[^*]+\\*\\*|__[^_]+__"), line, TokenType.KEYWORD)
                    addMatches(spans, Regex("https?://\\S+"), line, TokenType.TAG)
                }
            }

            SyntaxLanguage.PLAIN -> Unit
        }
        return spans.sortedBy { it.start }
    }

    private fun addMatches(out: MutableList<TokenSpan>, regex: Regex, text: String, type: TokenType) {
        for (m in regex.findAll(text)) {
            val start = m.range.first
            val end = m.range.last + 1
            if (end > start && !overlaps(out, start, end)) {
                out += TokenSpan(start, end, type)
            }
        }
    }

    private fun addKeywordMatches(out: MutableList<TokenSpan>, text: String, keywords: Set<String>) {
        for (m in wordRegex.findAll(text)) {
            if (m.value in keywords) {
                val start = m.range.first
                val end = m.range.last + 1
                if (!overlaps(out, start, end)) {
                    out += TokenSpan(start, end, TokenType.KEYWORD)
                }
            }
        }
    }

    private fun overlaps(existing: List<TokenSpan>, start: Int, end: Int): Boolean {
        return existing.any { start < it.end && end > it.start }
    }

    private fun isCommentStart(line: String, index: Int): Boolean {
        if (index == 0) return true
        val before = line.substring(0, index)
        val doubleQuotes = before.count { it == '"' }
        val singleQuotes = before.count { it == '\'' }
        return doubleQuotes % 2 == 0 && singleQuotes % 2 == 0
    }

    private fun findLineComment(line: String): Int {
        var inDouble = false
        var inSingle = false
        var i = 0
        while (i < line.length - 1) {
            val c = line[i]
            if (c == '\\' && (inDouble || inSingle)) {
                i += 2
                continue
            }
            if (c == '"' && !inSingle) inDouble = !inDouble
            else if (c == '\'' && !inDouble) inSingle = !inSingle
            else if (c == '/' && line[i + 1] == '/' && !inDouble && !inSingle) {
                return i
            }
            i++
        }
        return -1
    }
}
