package com.example.loom.util

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.input.OffsetMapping
import androidx.compose.ui.text.input.TransformedText
import androidx.compose.ui.text.input.VisualTransformation

/**
 * Code colours, as on the laptop: keywords, numbers, strings and comments in one pass (so a keyword inside a
 * string or comment keeps the string's colour). Each language adds its own keywords to the shared list, and
 * "#" starts a comment only where it does (Python, Shell, plain text).
 */
object CodeSyntax {
    private val BASE = listOf(
        "public", "private", "protected", "class", "interface", "fun", "def", "var", "val", "int", "float", "double", "string", "void",
        "static", "final", "const", "if", "else", "for", "while", "return", "import", "using", "namespace", "struct"
    )
    private val EXTRA: Map<String, List<String>> = mapOf(
        "Kotlin" to listOf("object", "when", "is", "in", "null", "true", "false", "override", "data", "sealed", "suspend", "this", "package", "try", "catch", "throw", "as", "enum", "companion", "lateinit", "Boolean", "String", "Int"),
        "Java" to listOf("new", "null", "true", "false", "this", "extends", "implements", "package", "try", "catch", "throw", "throws", "boolean", "char", "long", "enum", "switch", "case", "break", "continue", "String"),
        "Python" to listOf("from", "as", "in", "is", "not", "and", "or", "None", "True", "False", "elif", "lambda", "with", "try", "except", "finally", "raise", "pass", "break", "continue", "yield", "self", "global", "async", "await", "print"),
        "JavaScript" to listOf("let", "function", "new", "null", "undefined", "true", "false", "this", "export", "from", "async", "await", "try", "catch", "throw", "typeof", "of", "in", "switch", "case", "break", "continue", "default", "extends"),
        "TypeScript" to listOf("let", "function", "new", "null", "undefined", "true", "false", "this", "export", "from", "async", "await", "try", "catch", "throw", "typeof", "type", "of", "in", "number", "boolean", "any", "enum", "readonly", "switch", "case", "break", "default", "extends", "implements"),
        "C" to listOf("char", "long", "short", "unsigned", "signed", "sizeof", "typedef", "enum", "switch", "case", "break", "continue", "NULL", "include", "define"),
        "C++" to listOf("char", "long", "bool", "auto", "new", "delete", "nullptr", "true", "false", "this", "template", "typename", "std", "switch", "case", "break", "virtual", "include", "define"),
        "C#" to listOf("new", "null", "true", "false", "this", "bool", "char", "long", "var", "async", "await", "try", "catch", "throw", "switch", "case", "break", "override", "virtual", "get", "set"),
        "Go" to listOf("func", "package", "type", "map", "chan", "go", "defer", "range", "nil", "true", "false", "switch", "case", "break", "select", "bool", "error"),
        "Rust" to listOf("fn", "let", "mut", "impl", "trait", "enum", "match", "pub", "use", "mod", "self", "Self", "true", "false", "Some", "None", "Ok", "Err", "loop", "in", "as", "where", "crate"),
        "Swift" to listOf("func", "let", "init", "self", "nil", "true", "false", "guard", "switch", "case", "in", "extension", "protocol", "enum", "try", "catch", "throws"),
        "SQL" to listOf("select", "from", "where", "insert", "into", "values", "update", "set", "delete", "create", "table", "drop", "alter", "join", "left", "right", "inner", "on", "and", "or", "not", "null", "order", "by", "group", "having", "limit", "as", "distinct", "primary", "key"),
        "HTML" to listOf("html", "head", "body", "div", "span", "script", "style", "link", "meta", "title", "class", "id", "href", "src"),
        "CSS" to listOf("color", "background", "display", "flex", "grid", "margin", "padding", "border", "width", "height", "font", "position", "important"),
        "JSON" to listOf("true", "false", "null"),
        "Shell" to listOf("echo", "cd", "ls", "export", "then", "fi", "do", "done", "in", "case", "esac", "function", "local", "sudo")
    )
    private val HASH_COMMENTS = setOf("", "Plain text", "Python", "Shell")
    private val CASELESS = setOf("SQL", "HTML", "CSS")
    val keyword = Color(0xFFC678DD)
    val string = Color(0xFF98C379)
    val number = Color(0xFFD19A66)
    val comment = Color(0xFF5C6370)
    private val cache = HashMap<String, Regex>()

    fun pattern(language: String): Regex = cache.getOrPut(language) {
        val words = (BASE + EXTRA[language].orEmpty()).distinct().sortedByDescending { it.length }
        val c = if (language in HASH_COMMENTS) "//.*|#.*" else "//.*|/\\*[\\s\\S]*?(?:\\*/|$)" + (if (language == "SQL") "|--.*" else "")
        val re = "(" + c + ")|(\"(?:[^\"\\\\\\n]|\\\\.)*\"?|'(?:[^'\\\\\\n]|\\\\.)*'?|`[^`]*`?)|\\b(" + words.joinToString("|") { Regex.escape(it) } + ")\\b|\\b(\\d+(?:\\.\\d+)?)\\b"
        if (language in CASELESS) Regex(re, RegexOption.IGNORE_CASE) else Regex(re)
    }

    fun highlight(code: String, language: String): AnnotatedString = buildAnnotatedString {
        append(code)
        pattern(language).findAll(code).forEach { m ->
            if (m.value.isEmpty()) return@forEach
            val color = when {
                m.groups[1] != null -> comment
                m.groups[2] != null -> string
                m.groups[3] != null -> keyword
                else -> number
            }
            addStyle(SpanStyle(color = color), m.range.first, m.range.last + 1)
        }
    }
}

class CodeSyntaxTransformation(private val language: String = "") : VisualTransformation {
    override fun filter(text: AnnotatedString): TransformedText = TransformedText(CodeSyntax.highlight(text.text, language), OffsetMapping.Identity)
}
