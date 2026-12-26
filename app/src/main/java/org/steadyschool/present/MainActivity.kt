package org.steadyschool.present

import android.os.Bundle
import android.view.WindowManager
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import androidx.compose.animation.AnimatedContent
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.*
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.*
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.*
import androidx.compose.ui.unit.*
import androidx.core.graphics.PathParser
import androidx.core.view.WindowCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import kotlinx.coroutines.delay
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.util.Locale

class MainActivity : ComponentActivity() {
    private val vm by viewModels<SchoolViewModel>()
    override fun onResume() {
        super.onResume()
        vm.onResume()
    }
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        window.addFlags(WindowManager.LayoutParams.FLAG_SECURE)
        enableEdgeToEdge()
        setContent {
            val dark by vm.dark.collectAsStateWithLifecycle(false)
            val state by vm.ui.collectAsStateWithLifecycle()
            val view = LocalView.current
            SideEffect {
                val bars = WindowCompat.getInsetsController(window, view)
                bars.isAppearanceLightStatusBars = !dark
                bars.isAppearanceLightNavigationBars = !dark
            }
            LaunchedEffect(Unit) {
                while (true) {
                    delay(60000)
                    if (vm.ui.value.today != schoolDay()) vm.onResume()
                }
            }
            MaterialTheme(colorScheme = if (dark) Night else Day) {
                val host = remember { SnackbarHostState() }
                LaunchedEffect(state.message) {
                    state.message?.let {
                        host.showSnackbar(it, duration = SnackbarDuration.Short)
                        vm.notice(null)
                    }
                }
                Box(Modifier.fillMaxSize().background(colors.background).safeDrawingPadding()) {
                    val school = state.school
                    if (school == null) Login(vm, state.busy)
                    else key(school.teacher.id) {
                        Routes { page, navigate -> Workspace(page, navigate, school, state, vm, dark) }
                    }
                    if (state.busy) LinearProgressIndicator(Modifier.fillMaxWidth().align(Alignment.TopCenter))
                    SnackbarHost(host, Modifier.align(Alignment.BottomCenter).padding(bottom = 78.dp))
                }
            }
        }
    }
}

val Navy = Color(0xFF101B35)
val Blue = Color(0xFF315CBA)
val Sky = Color(0xFF5B8DEF)
val Day = lightColorScheme(primary = Blue, onPrimary = Color.White, background = Color(0xFFF5F7FC),
    surface = Color.White, onSurface = Navy, onBackground = Navy, onSurfaceVariant = Color(0xFF53627B),
    primaryContainer = Color(0xFFE0EBFF), onPrimaryContainer = Color(0xFF173C8A),
    outlineVariant = Color(0xFFDCE4F2), error = Color(0xFFBE2434))
val Night = darkColorScheme(primary = Color(0xFFA7C6FF), background = Color(0xFF0C1426),
    surface = Color(0xFF17243D), onSurface = Color.White, onBackground = Color.White,
    primaryContainer = Color(0xFF284679), onPrimaryContainer = Color.White,
    onSurfaceVariant = Color(0xFFB5C4DC), outlineVariant = Color(0xFF304361))
val colors @Composable get() = MaterialTheme.colorScheme
val good @Composable get() = if (colors.background.luminance() > .5f) Color(0xFF087849) else Color(0xFF68DEAA)
val amber @Composable get() = if (colors.background.luminance() > .5f) Color(0xFF945303) else Color(0xFFFFBD65)
val round = RoundedCornerShape(22.dp)
val compact = RoundedCornerShape(14.dp)
fun LocalDate.label(pattern: String = "d MMM") = format(DateTimeFormatter.ofPattern(pattern, Locale.ENGLISH))

enum class Page(val title: String, val path: String) {
    Home("Home", "M3 10L12 3L21 10V21H15V14H9V21H3Z"),
    Roll("Roll call", "M7 5H4V22H20V5H17M8 3H16V7H8ZM8 14L11 17L16 11"),
    Students("Students", "M16 8A4 4 0 1 1 8 8A4 4 0 1 1 16 8M4 21V19Q4 15 12 15Q20 15 20 19V21"),
    Follow("Follow-ups", "M3 4H21V17H10L4 21V17H3ZM8 9H16M8 13H13"),
    Profile("Profile", "M12 3L20 6V12Q20 18 12 22Q4 18 4 12V6ZM9 12L11 14L15 10")
}

@Composable
fun Glyph(path: String, tint: Color = colors.primary, size: Dp = 23.dp) {
    val vector = remember(path) { PathParser.createPathFromPathData(path).asComposePath() }
    Canvas(Modifier.size(size)) {
        val ratio = this.size.width / 24f
        drawContext.canvas.save()
        drawContext.canvas.scale(ratio, ratio)
        drawPath(vector, tint, style = Stroke(width = 1.85f, cap = StrokeCap.Round, join = StrokeJoin.Round))
        drawContext.canvas.restore()
    }
}

@Composable
fun Brand() {
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        Image(painterResource(R.drawable.mark), null, Modifier.size(40.dp).clip(RoundedCornerShape(12.dp)))
        Text("Present", fontSize = 25.sp, fontWeight = FontWeight.Bold, letterSpacing = (-.8).sp)
    }
}

@Composable
fun Heading(text: String) = Text(text, fontSize = 18.sp, fontWeight = FontWeight.Bold, letterSpacing = (-.3).sp)
@Composable
fun Hint(text: String, color: Color = colors.onSurfaceVariant) =
    Text(text, color = color, fontSize = 13.sp, lineHeight = 19.sp)
@Composable
fun Panel(modifier: Modifier = Modifier, content: @Composable ColumnScope.() -> Unit) {
    Surface(modifier.fillMaxWidth(), shape = round, shadowElevation = 1.dp, color = colors.surface) {
        Column(Modifier.padding(18.dp), verticalArrangement = Arrangement.spacedBy(12.dp), content = content)
    }
}

@Composable
fun Field(value: String, label: String, limit: Int = 100, secret: Boolean = false, multi: Boolean = false,
          changed: (String) -> Unit) {
    var reveal by remember { mutableStateOf(false) }
    OutlinedTextField(value, { if (it.length <= limit) changed(it) }, Modifier.fillMaxWidth(),
        label = { Text(label) }, shape = compact, singleLine = !multi, minLines = if (multi) 3 else 1,
        visualTransformation = if (secret && !reveal) PasswordVisualTransformation() else VisualTransformation.None,
        keyboardOptions = androidx.compose.foundation.text.KeyboardOptions(
            keyboardType = if (secret) KeyboardType.Password else if (label == "Email") KeyboardType.Email else KeyboardType.Text
        ),
        trailingIcon = if (!secret) null else ({
            TextButton(onClick = { reveal = !reveal }) { Text(if (reveal) "Hide" else "Show") }
        }))
}

@Composable
fun Action(label: String, enabled: Boolean = true, onClick: () -> Unit) {
    Button(onClick, Modifier.fillMaxWidth().heightIn(min = 52.dp), shape = compact, enabled = enabled) {
        Text(label, fontWeight = FontWeight.SemiBold, fontSize = 16.sp)
    }
}

private enum class Auth(val title: String) {
    Login("Sign in"), Register("Create account"), Recover("Send recovery code"), Reset("Update password")
}

@Composable
fun Login(vm: SchoolViewModel, busy: Boolean) {
    var mode by remember { mutableStateOf(Auth.Login) }
    var name by remember { mutableStateOf("") }
    var mail by remember { mutableStateOf("") }
    var password by remember(mode) { mutableStateOf("") }
    var code by remember(mode) { mutableStateOf("") }
    val valid = android.util.Patterns.EMAIL_ADDRESS.matcher(mail.trim()).matches()
    val ready = when (mode) {
        Auth.Login -> password.isNotEmpty()
        Auth.Register -> name.isNotBlank() && password.length >= 8
        Auth.Recover -> true
        Auth.Reset -> code.isNotBlank() && password.length >= 8
    }
    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
        Column(Modifier.widthIn(max = 510.dp).fillMaxWidth().verticalScroll(rememberScrollState()).padding(22.dp),
            verticalArrangement = Arrangement.spacedBy(18.dp)) {
            Brand()
            Text(if (mode == Auth.Login) "Welcome back" else mode.title,
                fontWeight = FontWeight.Bold, fontSize = 31.sp, lineHeight = 37.sp)
            Hint(when (mode) {
                Auth.Login -> if (vm.configured) "Sign in to review attendance and plan your next follow-up."
                    else "School access isn’t configured. Explore a fictional class in the demo."
                Auth.Register -> "Use your school email. A school administrator must approve your access."
                Auth.Recover -> "Enter your email to request a one-time code."
                Auth.Reset -> "Enter the code from your email and a new password."
            })
            if (vm.configured) Panel {
                if (mode == Auth.Register) Field(name, "Full name", 80) { name = it }
                Field(mail, "Email", 254) { mail = it }
                if (mode == Auth.Reset) Field(code, "Recovery code", 12) { code = it }
                if (mode != Auth.Recover) Field(password,
                    if (mode == Auth.Login) "Password" else "Password (8+ characters)", 128, true) { password = it }
                if (mode == Auth.Login) TextButton({ mode = Auth.Recover }, enabled = !busy) { Text("Forgot password?") }
                Action(mode.title, valid && ready && !busy) {
                    val address = mail.trim()
                    when (mode) {
                        Auth.Login -> vm.login(address, password)
                        Auth.Register -> vm.register(name.trim(), address, password) { mode = Auth.Login }
                        Auth.Recover -> vm.recover(address) { mode = Auth.Reset }
                        Auth.Reset -> vm.reset(address, code.trim(), password) { mode = Auth.Login }
                    }
                }
                TextButton({ mode = if (mode == Auth.Login) Auth.Register else Auth.Login }, enabled = !busy) {
                    Text(if (mode == Auth.Login) "Register as a teacher" else "Back to sign in")
                }
            }
            if (BuildConfig.DEBUG && mode == Auth.Login) {
                Surface(color = Navy, shape = round, contentColor = Color.White) {
                    Column(Modifier.fillMaxWidth().padding(22.dp), verticalArrangement = Arrangement.spacedBy(15.dp)) {
                        Glyph(Page.Roll.path, Color(0xFFBBD2FF), 32.dp)
                        Heading("A day in Class 8")
                        Hint("Take roll, review absence patterns and schedule a check-in. Use sample data only. Changes reset on exit.", Color(0xFFCFDEFF))
                        Button({ vm.demo() }, enabled = !busy, colors = ButtonDefaults.buttonColors(Color.White, Navy)) {
                            Text("Open demo classroom  →")
                        }
                    }
                }
            }
        }
    }
}
