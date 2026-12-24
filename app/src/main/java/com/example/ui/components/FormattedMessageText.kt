package com.example.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

private sealed class MdBlock {
    data class Heading(val level: Int, val text: String) : MdBlock()
    data class Paragraph(val text: String) : MdBlock()
    data class BulletItem(val indentLevel: Int, val text: String) : MdBlock()
    data class NumberedItem(val indentLevel: Int, val number: String, val text: String) : MdBlock()
    data class CodeBlock(val language: String, val code: String) : MdBlock()
    data class BlockQuote(val text: String) : MdBlock()
    data class MathBlock(val latex: String) : MdBlock()
    data object Divider : MdBlock()
}

/**
 * Pure Jetpack Compose rich renderer for Markdown + LaTeX math equations.
 * Supports headings, bold/italic/strikethrough, inline code, code blocks,
 * nested bullet & numbered lists, blockquotes, horizontal rules,
 * inline math ($...$, \(...\)), and block math ($$...$$, \[...\]).
 */
@Composable
fun FormattedMessageText(
    text: String,
    textColor: Color,
    accentColor: Color,
    isLightSurface: Boolean = false,
    fontSize: TextUnit = 14.sp,
    lineHeight: TextUnit = 20.sp,
    modifier: Modifier = Modifier
) {
    val blocks = remember(text) { parseMarkdownBlocks(text) }

    val codeBg = if (isLightSurface) Color(0xFFF1F5F9) else Color(0xFF0F172A)
    val codeBorder = if (isLightSurface) Color(0xFFE2E8F0) else Color(0xFF334155)
    val codeTextColor = if (isLightSurface) Color(0xFF0F172A) else Color(0xFFE2E8F0)
    val inlineCodeBg = if (isLightSurface) Color(0xFFE2E8F0).copy(alpha = 0.75f) else Color(0xFF1E293B)
    val mathBg = if (isLightSurface) Color(0xFFEEF2FF) else Color(0xFF1E1B4B).copy(alpha = 0.55f)
    val mathBorder = accentColor.copy(alpha = if (isLightSurface) 0.35f else 0.45f)
    val mathTextColor = if (isLightSurface) Color(0xFF1E1B4B) else Color(0xFFE0E7FF)
    val secondaryColor = textColor.copy(alpha = 0.72f)

    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(5.dp)
    ) {
        blocks.forEach { block ->
            when (block) {
                is MdBlock.Heading -> {
                    val hSize = when (block.level) {
                        1 -> fontSize * 1.32f
                        2 -> fontSize * 1.2f
                        3 -> fontSize * 1.08f
                        else -> fontSize * 1.02f
                    }
                    Spacer(modifier = Modifier.height(if (block.level <= 2) 4.dp else 2.dp))
                    Text(
                        text = parseInlineMarkdownAndLatex(
                            raw = block.text,
                            baseColor = textColor,
                            accentColor = accentColor,
                            inlineCodeBg = inlineCodeBg,
                            mathTextColor = mathTextColor
                        ),
                        style = MaterialTheme.typography.titleSmall.copy(
                            fontSize = hSize,
                            lineHeight = hSize * 1.3f,
                            fontWeight = FontWeight.Bold
                        ),
                        color = textColor
                    )
                }

                is MdBlock.Paragraph -> {
                    Text(
                        text = parseInlineMarkdownAndLatex(
                            raw = block.text,
                            baseColor = textColor,
                            accentColor = accentColor,
                            inlineCodeBg = inlineCodeBg,
                            mathTextColor = mathTextColor
                        ),
                        style = MaterialTheme.typography.bodyMedium.copy(
                            fontSize = fontSize,
                            lineHeight = lineHeight
                        ),
                        color = textColor
                    )
                }

                is MdBlock.BulletItem -> {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(start = (block.indentLevel * 14).dp),
                        verticalAlignment = Alignment.Top
                    ) {
                        Text(
                            text = if (block.indentLevel == 0) "•" else "◦",
                            style = MaterialTheme.typography.bodyMedium.copy(
                                fontSize = fontSize,
                                fontWeight = FontWeight.Bold
                            ),
                            color = accentColor,
                            modifier = Modifier.padding(end = 8.dp)
                        )
                        Text(
                            text = parseInlineMarkdownAndLatex(
                                raw = block.text,
                                baseColor = textColor,
                                accentColor = accentColor,
                                inlineCodeBg = inlineCodeBg,
                                mathTextColor = mathTextColor
                            ),
                            style = MaterialTheme.typography.bodyMedium.copy(
                                fontSize = fontSize,
                                lineHeight = lineHeight
                            ),
                            color = textColor,
                            modifier = Modifier.weight(1f)
                        )
                    }
                }

                is MdBlock.NumberedItem -> {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(start = (block.indentLevel * 14).dp),
                        verticalAlignment = Alignment.Top
                    ) {
                        Text(
                            text = "${block.number}.",
                            style = MaterialTheme.typography.bodyMedium.copy(
                                fontSize = fontSize,
                                fontWeight = FontWeight.Bold
                            ),
                            color = accentColor,
                            modifier = Modifier.padding(end = 7.dp)
                        )
                        Text(
                            text = parseInlineMarkdownAndLatex(
                                raw = block.text,
                                baseColor = textColor,
                                accentColor = accentColor,
                                inlineCodeBg = inlineCodeBg,
                                mathTextColor = mathTextColor
                            ),
                            style = MaterialTheme.typography.bodyMedium.copy(
                                fontSize = fontSize,
                                lineHeight = lineHeight
                            ),
                            color = textColor,
                            modifier = Modifier.weight(1f)
                        )
                    }
                }

                is MdBlock.BlockQuote -> {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 2.dp)
                            .clip(RoundedCornerShape(6.dp))
                            .background(accentColor.copy(alpha = if (isLightSurface) 0.08f else 0.12f))
                            .padding(vertical = 6.dp, horizontal = 10.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Box(
                            modifier = Modifier
                                .width(3.dp)
                                .height(20.dp)
                                .background(accentColor, RoundedCornerShape(2.dp))
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            text = parseInlineMarkdownAndLatex(
                                raw = block.text,
                                baseColor = secondaryColor,
                                accentColor = accentColor,
                                inlineCodeBg = inlineCodeBg,
                                mathTextColor = mathTextColor
                            ),
                            style = MaterialTheme.typography.bodyMedium.copy(
                                fontSize = fontSize * 0.96f,
                                lineHeight = lineHeight,
                                fontStyle = FontStyle.Italic
                            ),
                            color = secondaryColor,
                            modifier = Modifier.weight(1f)
                        )
                    }
                }

                is MdBlock.CodeBlock -> {
                    Surface(
                        color = codeBg,
                        shape = RoundedCornerShape(10.dp),
                        border = BorderStroke(1.dp, codeBorder),
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 2.dp)
                    ) {
                        Column(modifier = Modifier.padding(10.dp)) {
                            if (block.language.isNotBlank()) {
                                Text(
                                    text = block.language.uppercase(),
                                    fontSize = 9.sp,
                                    fontWeight = FontWeight.Bold,
                                    fontFamily = FontFamily.Monospace,
                                    color = accentColor,
                                    modifier = Modifier.padding(bottom = 4.dp)
                                )
                            }
                            Row(modifier = Modifier.horizontalScroll(rememberScrollState())) {
                                Text(
                                    text = block.code,
                                    fontFamily = FontFamily.Monospace,
                                    fontSize = (fontSize.value - 1.5f).coerceAtLeast(11f).sp,
                                    lineHeight = (lineHeight.value - 2f).coerceAtLeast(15f).sp,
                                    color = codeTextColor
                                )
                            }
                        }
                    }
                }

                is MdBlock.MathBlock -> {
                    Surface(
                        color = mathBg,
                        shape = RoundedCornerShape(12.dp),
                        border = BorderStroke(1.dp, mathBorder),
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 3.dp)
                    ) {
                        Row(
                            modifier = Modifier
                                .horizontalScroll(rememberScrollState())
                                .padding(horizontal = 14.dp, vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            MathEquationView(
                                latex = block.latex,
                                color = mathTextColor,
                                fontSize = (fontSize.value + 1.5f).sp
                            )
                        }
                    }
                }

                MdBlock.Divider -> {
                    HorizontalDivider(
                        modifier = Modifier.padding(vertical = 4.dp),
                        thickness = 1.dp,
                        color = textColor.copy(alpha = 0.16f)
                    )
                }
            }
        }
    }
}

@Composable
private fun MathEquationView(
    latex: String,
    color: Color,
    fontSize: TextUnit
) {
    val trimmed = latex.trim()
    val standaloneFraction = parseStandaloneFraction(trimmed)
    if (standaloneFraction != null) {
        val (prefix, num, den, suffix) = standaloneFraction
        Row(verticalAlignment = Alignment.CenterVertically) {
            if (prefix.isNotBlank()) {
                Text(
                    text = renderLatexToUnicode(prefix),
                    fontFamily = FontFamily.Serif,
                    fontStyle = FontStyle.Italic,
                    fontSize = fontSize,
                    color = color
                )
            }
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                modifier = Modifier.padding(horizontal = 4.dp)
            ) {
                Text(
                    text = renderLatexToUnicode(num),
                    fontFamily = FontFamily.Serif,
                    fontStyle = FontStyle.Italic,
                    fontSize = fontSize * 0.9f,
                    color = color,
                    modifier = Modifier.padding(horizontal = 4.dp)
                )
                Box(
                    modifier = Modifier
                        .height(1.2.dp)
                        .width((maxOf(num.length, den.length) * 8.5f).coerceIn(24f, 180f).dp)
                        .background(color)
                )
                Text(
                    text = renderLatexToUnicode(den),
                    fontFamily = FontFamily.Serif,
                    fontStyle = FontStyle.Italic,
                    fontSize = fontSize * 0.9f,
                    color = color,
                    modifier = Modifier.padding(horizontal = 4.dp)
                )
            }
            if (suffix.isNotBlank()) {
                Text(
                    text = renderLatexToUnicode(suffix),
                    fontFamily = FontFamily.Serif,
                    fontStyle = FontStyle.Italic,
                    fontSize = fontSize,
                    color = color
                )
            }
        }
    } else {
        Text(
            text = renderLatexToUnicode(trimmed),
            fontFamily = FontFamily.Serif,
            fontStyle = FontStyle.Italic,
            fontSize = fontSize,
            lineHeight = fontSize * 1.4f,
            color = color
        )
    }
}

private data class FractionParts(
    val prefix: String,
    val numerator: String,
    val denominator: String,
    val suffix: String
)

private fun parseStandaloneFraction(expr: String): FractionParts? {
    val idx = expr.indexOf("\\frac{")
    if (idx < 0) return null
    val numStart = idx + 6
    val numEnd = findMatchingBrace(expr, numStart - 1) ?: return null
    if (numEnd + 1 >= expr.length || expr[numEnd + 1] != '{') return null
    val denEnd = findMatchingBrace(expr, numEnd + 1) ?: return null
    val num = expr.substring(numStart, numEnd)
    val den = expr.substring(numEnd + 2, denEnd)
    val prefix = expr.substring(0, idx)
    val suffix = expr.substring(denEnd + 1)
    if (suffix.contains("\\frac{")) return null
    return FractionParts(prefix, num, den, suffix)
}

private fun findMatchingBrace(s: String, openIdx: Int): Int? {
    var depth = 0
    for (i in openIdx until s.length) {
        when (s[i]) {
            '{' -> depth++
            '}' -> {
                depth--
                if (depth == 0) return i
            }
        }
    }
    return null
}

private fun parseMarkdownBlocks(rawText: String): List<MdBlock> {
    val lines = rawText.replace("\r\n", "\n").split("\n")
    val blocks = mutableListOf<MdBlock>()
    var i = 0

    while (i < lines.size) {
        val line = lines[i]
        val trimmed = line.trim()

        if (trimmed.isEmpty()) {
            i++
            continue
        }

        // Fenced code block ```lang ... ```
        if (trimmed.startsWith("```")) {
            val lang = trimmed.removePrefix("```").trim()
            val codeLines = mutableListOf<String>()
            i++
            while (i < lines.size && !lines[i].trim().startsWith("```")) {
                codeLines.add(lines[i])
                i++
            }
            if (i < lines.size) i++
            blocks.add(MdBlock.CodeBlock(lang, codeLines.joinToString("\n")))
            continue
        }

        // Block math $$...$$ or \[...\]
        if (trimmed.startsWith("$$") || trimmed.startsWith("\\[")) {
            val isDollar = trimmed.startsWith("$$")
            val openTok = if (isDollar) "$$" else "\\["
            val closeTok = if (isDollar) "$$" else "\\]"
            val afterOpen = trimmed.removePrefix(openTok)
            if (afterOpen.contains(closeTok)) {
                blocks.add(MdBlock.MathBlock(afterOpen.substringBefore(closeTok).trim()))
                i++
                continue
            } else {
                val mathLines = mutableListOf<String>()
                if (afterOpen.isNotBlank()) mathLines.add(afterOpen)
                i++
                while (i < lines.size && !lines[i].contains(closeTok)) {
                    mathLines.add(lines[i])
                    i++
                }
                if (i < lines.size) {
                    val last = lines[i].substringBefore(closeTok).trim()
                    if (last.isNotBlank()) mathLines.add(last)
                    i++
                }
                blocks.add(MdBlock.MathBlock(mathLines.joinToString("\n").trim()))
                continue
            }
        }

        // Horizontal divider
        if (Regex("^([-*_])\\1{2,}$").matches(trimmed)) {
            blocks.add(MdBlock.Divider)
            i++
            continue
        }

        // Heading (# .. ####)
        val headingMatch = Regex("^(#{1,6})\\s+(.+)$").find(trimmed)
        if (headingMatch != null) {
            val level = headingMatch.groupValues[1].length
            val headingText = headingMatch.groupValues[2].trim()
            blocks.add(MdBlock.Heading(level, headingText))
            i++
            continue
        }

        // Blockquote
        if (trimmed.startsWith(">")) {
            blocks.add(MdBlock.BlockQuote(trimmed.removePrefix(">").trim()))
            i++
            continue
        }

        // Bullet list item
        val leadingSpaces = line.takeWhile { it == ' ' || it == '\t' }.length
        val indentLevel = (leadingSpaces / 2).coerceAtMost(3)
        val bulletMatch = Regex("^[-*•]\\s+(.+)$").find(trimmed)
        if (bulletMatch != null) {
            blocks.add(MdBlock.BulletItem(indentLevel, bulletMatch.groupValues[1].trim()))
            i++
            continue
        }

        // Numbered list item
        val numMatch = Regex("^(\\d+)[.)]\\s+(.+)$").find(trimmed)
        if (numMatch != null) {
            blocks.add(MdBlock.NumberedItem(indentLevel, numMatch.groupValues[1], numMatch.groupValues[2].trim()))
            i++
            continue
        }

        // Plain paragraph
        blocks.add(MdBlock.Paragraph(trimmed))
        i++
    }

    return blocks
}

private fun parseInlineMarkdownAndLatex(
    raw: String,
    baseColor: Color,
    accentColor: Color,
    inlineCodeBg: Color,
    mathTextColor: Color
): AnnotatedString = buildAnnotatedString {
    var i = 0
    val n = raw.length

    while (i < n) {
        // Inline LaTeX: \( ... \)
        if (i + 1 < n && raw[i] == '\\' && raw[i + 1] == '(') {
            val end = raw.indexOf("\\)", i + 2)
            if (end != -1) {
                val latex = raw.substring(i + 2, end)
                pushStyle(
                    SpanStyle(
                        fontFamily = FontFamily.Serif,
                        fontStyle = FontStyle.Italic,
                        color = mathTextColor
                    )
                )
                append(renderLatexToUnicode(latex))
                pop()
                i = end + 2
                continue
            }
        }

        // Inline LaTeX: $...$ (ignore escaped \$ or currency like $50 with no closing $)
        if (raw[i] == '$' && (i == 0 || raw[i - 1] != '\\')) {
            val end = raw.indexOf('$', i + 1)
            if (end > i + 1 && raw[i + 1] != ' ') {
                val candidate = raw.substring(i + 1, end)
                if (!candidate.contains('\n')) {
                    pushStyle(
                        SpanStyle(
                            fontFamily = FontFamily.Serif,
                            fontStyle = FontStyle.Italic,
                            color = mathTextColor
                        )
                    )
                    append(renderLatexToUnicode(candidate))
                    pop()
                    i = end + 1
                    continue
                }
            }
        }

        // Inline code: `code`
        if (raw[i] == '`') {
            val end = raw.indexOf('`', i + 1)
            if (end != -1) {
                val code = raw.substring(i + 1, end)
                pushStyle(
                    SpanStyle(
                        fontFamily = FontFamily.Monospace,
                        background = inlineCodeBg,
                        color = accentColor,
                        fontSize = 12.5.sp
                    )
                )
                append(" $code ")
                pop()
                i = end + 1
                continue
            }
        }

        // Bold + Italic: ***text***
        if (raw.startsWith("***", i)) {
            val end = raw.indexOf("***", i + 3)
            if (end != -1) {
                pushStyle(SpanStyle(fontWeight = FontWeight.Bold, fontStyle = FontStyle.Italic, color = baseColor))
                append(parseInlineMarkdownAndLatex(raw.substring(i + 3, end), baseColor, accentColor, inlineCodeBg, mathTextColor))
                pop()
                i = end + 3
                continue
            }
        }

        // Bold: **text** or __text__
        if (raw.startsWith("**", i) || raw.startsWith("__", i)) {
            val delim = raw.substring(i, i + 2)
            val end = raw.indexOf(delim, i + 2)
            if (end != -1) {
                pushStyle(SpanStyle(fontWeight = FontWeight.Bold, color = baseColor))
                append(parseInlineMarkdownAndLatex(raw.substring(i + 2, end), baseColor, accentColor, inlineCodeBg, mathTextColor))
                pop()
                i = end + 2
                continue
            }
        }

        // Strikethrough: ~~text~~
        if (raw.startsWith("~~", i)) {
            val end = raw.indexOf("~~", i + 2)
            if (end != -1) {
                pushStyle(SpanStyle(textDecoration = TextDecoration.LineThrough, color = baseColor.copy(alpha = 0.6f)))
                append(raw.substring(i + 2, end))
                pop()
                i = end + 2
                continue
            }
        }

        // Italic: *text*
        if (raw[i] == '*' && i + 1 < n && raw[i + 1] != ' ') {
            val end = raw.indexOf('*', i + 1)
            if (end != -1 && raw[end - 1] != ' ') {
                pushStyle(SpanStyle(fontStyle = FontStyle.Italic, color = baseColor))
                append(parseInlineMarkdownAndLatex(raw.substring(i + 1, end), baseColor, accentColor, inlineCodeBg, mathTextColor))
                pop()
                i = end + 1
                continue
            }
        }

        append(raw[i])
        i++
    }
}

private val latexSymbolMap = mapOf(
    "\\alpha" to "α", "\\beta" to "β", "\\gamma" to "γ", "\\delta" to "δ",
    "\\epsilon" to "ε", "\\varepsilon" to "ε", "\\zeta" to "ζ", "\\eta" to "η",
    "\\theta" to "θ", "\\vartheta" to "ϑ", "\\iota" to "ι", "\\kappa" to "κ",
    "\\lambda" to "λ", "\\mu" to "μ", "\\nu" to "ν", "\\xi" to "ξ",
    "\\pi" to "π", "\\rho" to "ρ", "\\sigma" to "σ", "\\tau" to "τ",
    "\\upsilon" to "υ", "\\phi" to "φ", "\\varphi" to "ϕ", "\\chi" to "χ",
    "\\psi" to "ψ", "\\omega" to "ω",
    "\\Gamma" to "Γ", "\\Delta" to "Δ", "\\Theta" to "Θ", "\\Lambda" to "Λ",
    "\\Xi" to "Ξ", "\\Pi" to "Π", "\\Sigma" to "Σ", "\\Phi" to "Φ",
    "\\Psi" to "Ψ", "\\Omega" to "Ω",
    "\\infty" to "∞", "\\partial" to "∂", "\\nabla" to "∇",
    "\\sum" to "∑", "\\prod" to "∏", "\\int" to "∫", "\\iint" to "∬", "\\oint" to "∮",
    "\\times" to "×", "\\div" to "÷", "\\cdot" to "·", "\\pm" to "±", "\\mp" to "∓",
    "\\leq" to "≤", "\\le" to "≤", "\\geq" to "≥", "\\ge" to "≥",
    "\\neq" to "≠", "\\ne" to "≠", "\\approx" to "≈", "\\equiv" to "≡", "\\propto" to "∝",
    "\\rightarrow" to "→", "\\to" to "→", "\\leftarrow" to "←",
    "\\Rightarrow" to "⇒", "\\Leftarrow" to "⇐", "\\Leftrightarrow" to "⇔", "\\iff" to "⇔",
    "\\in" to "∈", "\\notin" to "∉", "\\subset" to "⊂", "\\subseteq" to "⊆",
    "\\supset" to "⊃", "\\supseteq" to "⊇", "\\cup" to "∪", "\\cap" to "∩",
    "\\emptyset" to "∅", "\\forall" to "∀", "\\exists" to "∃", "\\neg" to "¬",
    "\\land" to "∧", "\\lor" to "∨", "\\degree" to "°", "\\circ" to "∘",
    "\\ldots" to "…", "\\cdots" to "⋯", "\\dots" to "…"
)

private val superscriptMap = mapOf(
    '0' to '⁰', '1' to '¹', '2' to '²', '3' to '³', '4' to '⁴',
    '5' to '⁵', '6' to '⁶', '7' to '⁷', '8' to '⁸', '9' to '⁹',
    '+' to '⁺', '-' to '⁻', '=' to '⁼', '(' to '⁽', ')' to '⁾',
    'n' to 'ⁿ', 'i' to 'ⁱ', 'x' to 'ˣ', 'y' to 'ʸ'
)

private val subscriptMap = mapOf(
    '0' to '₀', '1' to '₁', '2' to '₂', '3' to '₃', '4' to '₄',
    '5' to '₅', '6' to '₆', '7' to '₇', '8' to '₈', '9' to '₉',
    '+' to '₊', '-' to '₋', '=' to '₌', '(' to '₍', ')' to '₎',
    'a' to 'ₐ', 'e' to 'ₑ', 'h' to 'ₕ', 'i' to 'ᵢ', 'j' to 'ⱼ',
    'k' to 'ₖ', 'l' to 'ₗ', 'm' to 'ₘ', 'n' to 'ₙ', 'o' to 'ₒ',
    'p' to 'ₚ', 'r' to 'ᵣ', 's' to 'ₛ', 't' to 'ₜ', 'u' to 'ᵤ',
    'v' to 'ᵥ', 'x' to 'ₓ'
)

private fun renderLatexToUnicode(input: String): String {
    var s = input
        .replace("\\left", "")
        .replace("\\right", "")
        .replace("\\quad", "  ")
        .replace("\\qquad", "    ")
        .replace("\\,", " ")
        .replace("\\;", " ")
        .replace("\\!", "")

    // Unwrap \text{...} / \mathrm{...} / \mathbf{...}
    s = Regex("\\\\(?:text|mathrm|mathbf|mathit|operatorname)\\{([^}]*)\\}").replace(s) { it.groupValues[1] }

    // Replace \sqrt{...} and \sqrt[n]{...}
    s = Regex("\\\\sqrt\\[([^\\]]+)]\\{([^}]*)\\}").replace(s) { m ->
        "${toSuperscript(m.groupValues[1])}√(${m.groupValues[2]})"
    }
    s = Regex("\\\\sqrt\\{([^}]*)\\}").replace(s) { m -> "√(${m.groupValues[1]})" }

    // Replace inline \frac{a}{b}
    var guard = 0
    while (s.contains("\\frac{") && guard < 8) {
        guard++
        val idx = s.indexOf("\\frac{")
        val numEnd = findMatchingBrace(s, idx + 5) ?: break
        if (numEnd + 1 >= s.length || s[numEnd + 1] != '{') break
        val denEnd = findMatchingBrace(s, numEnd + 1) ?: break
        val num = s.substring(idx + 6, numEnd)
        val den = s.substring(numEnd + 2, denEnd)
        s = s.substring(0, idx) + "($num)/($den)" + s.substring(denEnd + 1)
    }

    // Replace LaTeX commands (longest first so \rightarrow matches before \to)
    latexSymbolMap.entries.sortedByDescending { it.key.length }.forEach { (k, v) ->
        s = s.replace(k, v)
    }

    // Superscripts ^{...} and ^x
    s = Regex("\\^\\{([^}]*)\\}").replace(s) { toSuperscript(it.groupValues[1]) }
    s = Regex("\\^([0-9a-zA-Z+-])").replace(s) { toSuperscript(it.groupValues[1]) }

    // Subscripts _{...} and _x
    s = Regex("_\\{([^}]*)\\}").replace(s) { toSubscript(it.groupValues[1]) }
    s = Regex("_([0-9a-zA-Z+-])").replace(s) { toSubscript(it.groupValues[1]) }

    return s.replace("{", "").replace("}", "").trim()
}

private fun toSuperscript(str: String): String =
    if (str.all { superscriptMap.containsKey(it) }) str.map { superscriptMap[it] ?: it }.joinToString("") else "^($str)"

private fun toSubscript(str: String): String =
    if (str.all { subscriptMap.containsKey(it) }) str.map { subscriptMap[it] ?: it }.joinToString("") else "_($str)"
