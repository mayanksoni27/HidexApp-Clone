package com.privacyvault.app.ui.auth

import android.content.res.Configuration
import android.widget.Toast
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.History
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableDoubleStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.privacyvault.app.ui.util.appViewModel
import com.privacyvault.app.ui.util.findActivity
import com.privacyvault.app.ui.util.vaultApp
import java.math.BigDecimal
import java.math.MathContext
import kotlin.math.PI
import kotlin.math.E
import kotlin.math.abs
import kotlin.math.acos
import kotlin.math.asin
import kotlin.math.atan
import kotlin.math.cbrt
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.floor
import kotlin.math.ln
import kotlin.math.log10
import kotlin.math.pow
import kotlin.math.sin
import kotlin.math.sqrt
import kotlin.math.tan

private val BASIC_ROWS = listOf(
    listOf("AC", "⌫", "%", "÷"),
    listOf("7", "8", "9", "×"),
    listOf("4", "5", "6", "−"),
    listOf("1", "2", "3", "+"),
    listOf("( )", "0", ".", "=")
)

private val SCI_ROWS = listOf(
    listOf("sin", "cos", "tan", "ln", "log"),
    listOf("sin⁻¹", "cos⁻¹", "tan⁻¹", "√", "xʸ"),
    listOf("x²", "n!", "π", "e", "ans"),
    listOf("MC", "MR", "M+", "M−", "1/x")
)

private const val OPS = "+−×÷^"
private val TOKEN_AT_END = Regex("(asin\\(|acos\\(|atan\\(|sin\\(|cos\\(|tan\\(|log\\(|ln\\(|√\\(|ans)$")

/**
 * A full scientific calculator that doubles as the vault's disguise.
 * Typing the secret PIN (4–6 digits) and pressing "=" unlocks the vault (real PIN → real vault, decoy PIN → decoy vault).
 * Long-press "AC" opens the PIN-reset dialog. History and memory live in RAM only and vanish when the vault locks.
 */
@OptIn(ExperimentalFoundationApi::class)
@Composable
fun CalculatorScreen() {
    val ctx = LocalContext.current
    val container = ctx.vaultApp().container
    val activity = ctx.findActivity()
    val vm = appViewModel<AuthViewModel>()
    val haptic = LocalHapticFeedback.current
    val clipboard = LocalClipboardManager.current
    val landscape = LocalConfiguration.current.orientation == Configuration.ORIENTATION_LANDSCAPE

    var expr by remember { mutableStateOf("") }
    var degrees by remember { mutableStateOf(true) }
    var sciOpen by remember { mutableStateOf(false) }
    var justEvaluated by remember { mutableStateOf(false) }
    var ans by remember { mutableDoubleStateOf(0.0) }
    var memory by remember { mutableDoubleStateOf(0.0) }
    var hasMemory by remember { mutableStateOf(false) }
    var showHistory by remember { mutableStateOf(false) }
    var showReset by remember { mutableStateOf(false) }
    var lastExpr by remember { mutableStateOf("") }
    var lastAns by remember { mutableDoubleStateOf(0.0) }
    val history = remember { mutableStateListOf<Pair<String, String>>() }
    val showSci = sciOpen || landscape

    val hasOperators = expr.any { !it.isDigit() && it != '.' }
    val preview = remember(expr, degrees, ans) {
        if (hasOperators) CalculatorEngine.evaluate(expr, degrees, ans) else null
    }

    fun openCount() = expr.count { it == '(' }
    fun closeCount() = expr.count { it == ')' }
    fun beginIfEvaluated() {
        if (justEvaluated) {
            expr = ""
            lastExpr = ""
            justEvaluated = false
        }
    }

    fun append(token: String) {
        if (expr.length + token.length > 70) return
        beginIfEvaluated()
        expr += token
    }

    fun applyOperator(op: String) {
        justEvaluated = false
        if (expr.isEmpty()) {
            if (op == "−") expr = "−"
            return
        }
        val last = expr.last()
        expr = when {
            last == '(' -> if (op == "−") expr + op else expr
            last in OPS -> if (expr.length > 1) expr.dropLast(1) + op else expr
            else -> expr + op
        }
    }

    fun dot() {
        beginIfEvaluated()
        val run = expr.takeLastWhile { it.isDigit() || it == '.' }
        if (run.contains('.')) return
        expr += if (run.isEmpty()) "0." else "."
    }

    fun backspace() {
        if (justEvaluated) {
            expr = ""
            lastExpr = ""
            justEvaluated = false
            return
        }
        val m = TOKEN_AT_END.find(expr)
        expr = if (m != null) expr.dropLast(m.value.length) else expr.dropLast(1)
    }

    fun smartParen() {
        beginIfEvaluated()
        val last = expr.lastOrNull()
        val canClose = openCount() > closeCount() && last != null && (last.isDigit() || last == ')' || last == '!' || last == '%' || last == 'π' || last == 'e' || last == 's')
        if (canClose) {
            expr += ")"
        } else {
            val implicit = last != null && (last.isDigit() || last == ')' || last == 'π' || last == 'e' || last == '%')
            expr += if (implicit) "×(" else "("
        }
    }

    fun currentValue(): Double? = when {
        expr.isEmpty() -> null
        !hasOperators -> expr.toDoubleOrNull()
        else -> try { CalculatorEngine.evaluateDouble(expr, degrees, ans) } catch (e: Exception) { null }
    }

    fun endsOperand(): Boolean {
        val c = expr.lastOrNull() ?: return false
        return c.isDigit() || c == ')' || c == 'π' || c == 'e' || c == 's' || c == '!' || c == '%'
    }

    // DEG/RAD: switch the mode and, if a result is on screen, recalculate it in the new mode.
    fun setMode(deg: Boolean) {
        if (deg == degrees) return
        degrees = deg
        if (justEvaluated && lastExpr.isNotEmpty()) {
            val src = lastExpr.removeSuffix(" =")
            val v = try { CalculatorEngine.evaluateDouble(src, deg, lastAns) } catch (e: Exception) { null }
            if (v != null) {
                ans = v
                expr = CalculatorEngine.format(v)
            }
        }
    }

    fun onEquals() {
        if (expr.isEmpty()) return
        // Secret PIN entry
        if (expr.all { it.isDigit() } && expr.length in 4..6) {
            val r = vm.attempt(expr)
            if (r is AuthResult.Wrong && r.captureIntruder && activity != null) container.intruder.capture(activity)
            if (r !is AuthResult.Wrong) return
        }
        val v = try { CalculatorEngine.evaluateDouble(expr, degrees, ans) } catch (e: Exception) { null }
        if (v == null) {
            Toast.makeText(ctx, "Invalid expression", Toast.LENGTH_SHORT).show()
            return
        }
        val text = CalculatorEngine.format(v)
        history.add(expr to text)
        if (history.size > 60) history.removeAt(0)
        lastExpr = expr
        lastAns = ans
        ans = v
        expr = text
        justEvaluated = true
    }

    fun key(label: String) {
        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
        when (label) {
            "AC" -> { expr = ""; lastExpr = ""; justEvaluated = false }
            "⌫" -> backspace()
            "=" -> onEquals()
            "." -> dot()
            "( )" -> smartParen()
            "+", "−", "×", "÷" -> applyOperator(label)
            "xʸ" -> applyOperator("^")
            "%" -> if (endsOperand()) { justEvaluated = false; expr += "%" }
            "n!" -> if (endsOperand()) { justEvaluated = false; expr += "!" }
            "x²" -> if (endsOperand()) { justEvaluated = false; expr += "^2" }
            "1/x" -> {
                val v = currentValue()
                if (v != null && v != 0.0) {
                    lastExpr = "1/($expr)"
                    lastAns = ans
                    ans = 1.0 / v
                    expr = CalculatorEngine.format(ans)
                    justEvaluated = true
                }
            }
            "sin", "cos", "tan", "ln", "log" -> append("$label(")
            "sin⁻¹" -> append("asin(")
            "cos⁻¹" -> append("acos(")
            "tan⁻¹" -> append("atan(")
            "√" -> append("√(")
            "π", "e", "ans" -> append(label)
            "MC" -> { memory = 0.0; hasMemory = false }
            "MR" -> if (hasMemory) append(CalculatorEngine.format(memory).replace("E", "e"))
            "M+" -> currentValue()?.let { memory += it; hasMemory = true }
            "M−" -> currentValue()?.let { memory -= it; hasMemory = true }
            else -> append(label) // digits
        }
    }

    Column(Modifier.fillMaxSize().navigationBarsPadding().padding(start = 12.dp, end = 12.dp, top = 8.dp, bottom = 24.dp)) {
        // top bar: history · DEG/RAD · SCI · memory badge
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            IconButton(onClick = { showHistory = true }) { Icon(Icons.Filled.History, "History") }
            DegRadToggle(degrees) { setMode(it) }
            Box(Modifier.padding(start = 8.dp)) {
                if (!landscape) {
                    FilterChip(selected = sciOpen, onClick = { sciOpen = !sciOpen }, label = { Text("Scientific") })
                }
            }
            Box(Modifier.weight(1f))
            if (hasMemory) Text("M", color = MaterialTheme.colorScheme.primary, style = MaterialTheme.typography.titleMedium)
        }

        // display
        Column(
            Modifier.weight(if (showSci && !landscape) 0.7f else 1f).fillMaxWidth()
                .combinedClickable(
                    onClick = {},
                    onLongClick = {
                        val text = if (justEvaluated) expr else (preview ?: expr)
                        if (text.isNotEmpty()) {
                            clipboard.setText(AnnotatedString(text))
                            haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                            Toast.makeText(ctx, "Copied", Toast.LENGTH_SHORT).show()
                        }
                    }
                ).padding(horizontal = 8.dp),
            horizontalAlignment = Alignment.End,
            verticalArrangement = Arrangement.Bottom
        ) {
            Text(
                if (justEvaluated && lastExpr.isNotEmpty()) "$lastExpr =" else " ",
                style = MaterialTheme.typography.titleMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis
            )
            val size = when {
                expr.length <= 8 -> 56.sp
                expr.length <= 12 -> 44.sp
                expr.length <= 20 -> 34.sp
                else -> 26.sp
            }
            Text(
                expr.ifEmpty { "0" }, fontSize = size, textAlign = TextAlign.End, maxLines = 3,
                overflow = TextOverflow.Ellipsis, modifier = Modifier.fillMaxWidth()
            )
            Text(
                if (!justEvaluated && preview != null) "= $preview" else " ",
                style = MaterialTheme.typography.headlineSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis
            )
        }

        // keys
        if (landscape) {
            Row(Modifier.weight(2.2f).fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                KeyGrid(SCI_ROWS, Modifier.weight(5f), { k -> key(k) }) { if (it == "MR") { memory = 0.0; hasMemory = false } }
                KeyGrid(BASIC_ROWS, Modifier.weight(4f), { k -> key(k) }) { if (it == "AC") showReset = true }
            }
        } else {
            if (showSci) KeyGrid(SCI_ROWS, Modifier.weight(0.95f).fillMaxWidth(), { k -> key(k) }) { if (it == "MR") { memory = 0.0; hasMemory = false } }
            KeyGrid(BASIC_ROWS, Modifier.weight(if (showSci) 1.7f else 1.5f).fillMaxWidth(), { k -> key(k) }) { if (it == "AC") showReset = true }
        }
    }

    if (showHistory) {
        AlertDialog(
            onDismissRequest = { showHistory = false },
            title = { Text("History") },
            text = {
                if (history.isEmpty()) {
                    Text("Your calculations will appear here.")
                } else {
                    LazyColumn {
                        items(history.reversed()) { (e, r) ->
                            Column(
                                Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp))
                                    .combinedClickable(onClick = {
                                        expr = r
                                        lastExpr = e
                                        lastAns = ans
                                        justEvaluated = true
                                        showHistory = false
                                    }).padding(8.dp),
                                horizontalAlignment = Alignment.End
                            ) {
                                Text(e, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                Text("= $r", style = MaterialTheme.typography.titleLarge, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            }
                        }
                    }
                }
            },
            confirmButton = { TextButton(onClick = { showHistory = false }) { Text("Close") } },
            dismissButton = { if (history.isNotEmpty()) TextButton(onClick = { history.clear() }) { Text("Clear") } }
        )
    }
    if (showReset) RecoveryDialog(vm) { showReset = false }
}

@Composable
private fun DegRadToggle(degrees: Boolean, onChange: (Boolean) -> Unit) {
    val scheme = MaterialTheme.colorScheme
    Row(
        Modifier.clip(RoundedCornerShape(50)).background(scheme.secondaryContainer).padding(2.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        listOf(true to "DEG", false to "RAD").forEach { (isDeg, label) ->
            val selected = degrees == isDeg
            Box(
                Modifier.clip(RoundedCornerShape(50))
                    .background(if (selected) scheme.primary else Color.Transparent)
                    .clickable { onChange(isDeg) }
                    .padding(horizontal = 14.dp, vertical = 8.dp),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    label, fontSize = 13.sp,
                    color = if (selected) scheme.onPrimary else scheme.onSecondaryContainer
                )
            }
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun KeyGrid(
    rows: List<List<String>>,
    modifier: Modifier,
    onKey: (String) -> Unit,
    onLong: (String) -> Unit
) {
    val scheme = MaterialTheme.colorScheme
    Column(modifier, verticalArrangement = Arrangement.spacedBy(6.dp)) {
        rows.forEach { row ->
            Row(Modifier.weight(1f).fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                row.forEach { label ->
                    val isDigit = label.length == 1 && label[0].isDigit() || label == "."
                    val isOp = label in listOf("+", "−", "×", "÷")
                    val isFunc = rows.size == 4
                    val bg: Color
                    val fg: Color
                    when {
                        label == "=" -> { bg = scheme.primary; fg = scheme.onPrimary }
                        isOp -> { bg = scheme.primaryContainer; fg = scheme.onPrimaryContainer }
                        label in listOf("AC", "⌫", "%", "( )") -> { bg = scheme.secondaryContainer; fg = scheme.onSecondaryContainer }
                        isFunc -> { bg = scheme.tertiaryContainer; fg = scheme.onTertiaryContainer }
                        else -> { bg = scheme.surfaceVariant; fg = scheme.onSurfaceVariant }
                    }
                    Box(
                        Modifier.weight(1f).fillMaxHeight().clip(RoundedCornerShape(20.dp)).background(bg)
                            .combinedClickable(onClick = { onKey(label) }, onLongClick = { onLong(label) }),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(label, fontSize = if (isFunc) 17.sp else if (isDigit || isOp) 28.sp else 22.sp, color = fg, maxLines = 1)
                    }
                }
            }
        }
    }
}

// ───────── Calculator engine (merged here so only this one file needs uploading) ─────────

class CalcException(message: String) : Exception(message)

/**
 * Scientific calculator engine (pure Kotlin, no Android dependencies).
 * Supports + − × ÷ ^ % ! ( ), sin cos tan asin acos atan log ln sqrt cbrt abs exp, π, e, ans,
 * DEG/RAD mode, implicit multiplication (2π, 3(4), (2)(3)) and "200 + 10%" = 220.
 */
object CalculatorEngine {

    /** Returns the formatted result, or null when the expression is invalid (UI shows "Error"). */
    fun evaluate(input: String, degrees: Boolean = true, ans: Double = 0.0): String? = try {
        format(evaluateDouble(input, degrees, ans))
    } catch (e: Exception) {
        null
    }

    fun evaluateDouble(input: String, degrees: Boolean = true, ans: Double = 0.0): Double {
        var s = input.lowercase()
            .replace('×', '*').replace('÷', '/').replace('−', '-')
            .replace("√", "sqrt").replace("π", "pi")
            .replace(" ", "").replace(",", "")
        if (s.isEmpty()) throw CalcException("empty")
        val open = s.count { it == '(' }
        val close = s.count { it == ')' }
        if (open > close) s += ")".repeat(open - close)
        val v = Parser(s, degrees, ans).parseAll()
        if (v.isNaN() || v.isInfinite()) throw CalcException("math error")
        return v
    }

    fun format(v: Double): String {
        if (v == 0.0) return "0"
        val a = abs(v)
        val bd = BigDecimal(v).round(MathContext(12)).stripTrailingZeros()
        if (a >= 1e15 || a < 1e-9) {
            val exp10 = floor(log10(a)).toInt()
            val mantissa = bd.movePointLeft(exp10).stripTrailingZeros().toPlainString()
            return "${mantissa}E$exp10"
        }
        return bd.toPlainString()
    }

    private class Parser(val s: String, val degrees: Boolean, val ans: Double) {
        var pos = 0
        private var lastFactorPercent = false
        private var lastTermPercent = false

        fun parseAll(): Double {
            val v = expr()
            if (pos != s.length) throw CalcException("unexpected '${s[pos]}'")
            return v
        }

        private fun peek(): Char? = if (pos < s.length) s[pos] else null

        private fun expr(): Double {
            var v = term()
            while (true) {
                val c = peek()
                if (c == '+' || c == '-') {
                    pos++
                    val r = term()
                    // "200 + 10%" means 200 + 10% of 200
                    val rr = if (lastTermPercent) v * r else r
                    v = if (c == '+') v + rr else v - rr
                } else break
            }
            return v
        }

        private fun term(): Double {
            var v = unary()
            var pct = lastFactorPercent
            while (true) {
                val c = peek()
                if (c == '*' || c == '/') {
                    pos++
                    val r = unary()
                    v = if (c == '*') v * r else {
                        if (r == 0.0) throw CalcException("divide by zero")
                        v / r
                    }
                    pct = false
                } else if (c != null && (c.isDigit() || c == '.' || c == '(' || c.isLetter())) {
                    v *= unary() // implicit multiplication: 2π, 3(4), (2)(3)
                    pct = false
                } else break
            }
            lastTermPercent = pct
            return v
        }

        private fun unary(): Double {
            val c = peek()
            if (c == '-') { pos++; return -unary() }
            if (c == '+') { pos++; return unary() }
            return power()
        }

        private fun power(): Double {
            val base = postfix()
            if (peek() == '^') {
                pos++
                val exponent = unary() // right-associative: 2^3^2 = 2^(3^2)
                lastFactorPercent = false
                return base.pow(exponent)
            }
            return base
        }

        private fun postfix(): Double {
            var v = primary()
            var percent = false
            while (true) {
                val c = peek()
                if (c == '!') {
                    pos++
                    v = factorial(v)
                    percent = false
                } else if (c == '%') {
                    pos++
                    v /= 100.0
                    percent = true
                } else break
            }
            lastFactorPercent = percent
            return v
        }

        private fun primary(): Double {
            val c = peek() ?: throw CalcException("unexpected end")
            if (c.isDigit() || c == '.') return number()
            if (c == '(') {
                pos++
                val v = expr()
                if (peek() != ')') throw CalcException("missing )")
                pos++
                return v
            }
            if (c.isLetter()) {
                val start = pos
                while (pos < s.length && s[pos].isLetter()) pos++
                val name = s.substring(start, pos)
                return when (name) {
                    "pi" -> PI
                    "e" -> E
                    "ans" -> ans
                    else -> function(name)
                }
            }
            throw CalcException("unexpected '$c'")
        }

        private fun number(): Double {
            val start = pos
            var dots = 0
            while (pos < s.length && (s[pos].isDigit() || s[pos] == '.')) {
                if (s[pos] == '.') dots++
                pos++
            }
            if (dots > 1) throw CalcException("bad number")
            // scientific notation (e.g. 1.5e-3 or a result like 1.2E30 fed back into the next calculation)
            if (pos < s.length && s[pos] == 'e') {
                var p = pos + 1
                if (p < s.length && (s[p] == '+' || s[p] == '-')) p++
                if (p < s.length && s[p].isDigit()) {
                    while (p < s.length && s[p].isDigit()) p++
                    pos = p
                }
            }
            return s.substring(start, pos).toDouble()
        }

        private fun function(name: String): Double {
            // sin(30)^2 must be (sin 30)^2, so with brackets read only the bracket group as the argument;
            // the caller (power / postfix) then applies ^ and ! to the function's result.
            val arg = if (peek() == '(') {
                pos++
                val inner = expr()
                if (peek() != ')') throw CalcException("missing )")
                pos++
                inner
            } else unary()
            fun rad(x: Double) = if (degrees) Math.toRadians(x) else x
            fun deg(x: Double) = if (degrees) Math.toDegrees(x) else x
            fun snap(x: Double) = if (abs(x) < 1e-12) 0.0 else x
            return when (name) {
                "sin" -> snap(sin(rad(arg)))
                "cos" -> snap(cos(rad(arg)))
                "tan" -> {
                    val r = if (degrees) arg % 180.0 else Double.NaN
                    if (degrees && abs(abs(r) - 90.0) < 1e-9) throw CalcException("tan undefined")
                    snap(tan(rad(arg)))
                }
                "asin" -> { if (arg < -1 || arg > 1) throw CalcException("domain"); snap(deg(asin(arg))) }
                "acos" -> { if (arg < -1 || arg > 1) throw CalcException("domain"); snap(deg(acos(arg))) }
                "atan" -> snap(deg(atan(arg)))
                "log" -> { if (arg <= 0) throw CalcException("domain"); log10(arg) }
                "ln" -> { if (arg <= 0) throw CalcException("domain"); ln(arg) }
                "sqrt" -> { if (arg < 0) throw CalcException("domain"); sqrt(arg) }
                "cbrt" -> cbrt(arg)
                "abs" -> abs(arg)
                "exp" -> exp(arg)
                else -> throw CalcException("unknown function $name")
            }
        }

        private fun factorial(v: Double): Double {
            if (v < 0 || v != floor(v) || v > 170) throw CalcException("factorial domain")
            var r = 1.0
            for (i in 2..v.toInt()) r *= i
            return r
        }
    }
}
