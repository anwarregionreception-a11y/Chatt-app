package com.example.ui.screens

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.foundation.border
import com.rabbta.chatapp.v1.R
import com.example.data.SavedAccount
import com.example.ui.AuthUiState
import kotlinx.coroutines.delay
import com.example.domain.UserIds
import com.example.domain.UserNames

@Composable
fun LoginScreen(
    authState: AuthUiState,
    onLogin: (String, String) -> Unit,
    onRegister: (String, String, String, String, Boolean, Int, String, String) -> Unit,
    savedAccounts: List<SavedAccount>,
    onSelectAccount: (String) -> Unit,
    onForgotPassword: (String) -> Unit,
    onClearError: () -> Unit,
    onClearInfo: () -> Unit,
    modifier: Modifier = Modifier
) {
    var identifier by remember { mutableStateOf("") }
    var password by remember { mutableStateOf("") }
    var showPassword by remember { mutableStateOf(false) }
    var showForgotDialog by remember { mutableStateOf(false) }
    var showRegisterDialog by remember { mutableStateOf(false) }

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(Galaxy.backdrop)
            .verticalScroll(rememberScrollState())
            .windowInsetsPadding(WindowInsets.safeDrawing)
            .padding(horizontal = 20.dp, vertical = 8.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        // GalaxyOra picture at the top
        Image(
            painter = painterResource(id = R.drawable.login_top),
            contentDescription = "GalaxyOra",
            contentScale = ContentScale.FillWidth,
            modifier = Modifier.fillMaxWidth().widthIn(max = 540.dp)
                .graphicsLayer { compositingStrategy = androidx.compose.ui.graphics.CompositingStrategy.Offscreen }
                .drawWithContent {
                    drawContent()
                    drawRect(
                        Brush.verticalGradient(0.75f to Color.Black, 1f to Color.Transparent),
                        blendMode = androidx.compose.ui.graphics.BlendMode.DstIn
                    )
                }
        )
        if (false) {
        // Hero Banner (the old picture)
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .widthIn(max = 540.dp)
                .height(176.dp)
                .clip(RoundedCornerShape(24.dp))
        ) {
            Image(
                painter = painterResource(id = R.drawable.img_login_hero),
                contentDescription = "Millionaire Community Hero",
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize()
            )
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(
                        Brush.verticalGradient(
                            listOf(Color.Transparent, Color(0xCC080808))
                        )
                    )
            )
            Column(
                modifier = Modifier
                    .align(Alignment.BottomStart)
                    .padding(18.dp)
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Icon(
                        imageVector = Icons.Filled.Forum,
                        contentDescription = null,
                        tint = Color(0xFFFFD76A),
                        modifier = Modifier.size(26.dp)
                    )
                    Text(
                        text = "Millionaire",
                        style = MaterialTheme.typography.displaySmall,
                        color = Color.White
                    )
                }
                Text(
                    text = "Simple Friends Chat, Coin Groups & Authority",
                    style = MaterialTheme.typography.bodyMedium,
                    color = Color.White.copy(alpha = 0.88f)
                )
            }
        }

        }

        // Main Login Card (no box now: the fields float on the night sky)
        Card(
            modifier = Modifier
                .fillMaxWidth()
                .widthIn(max = 540.dp),
            shape = RoundedCornerShape(22.dp),
            colors = CardDefaults.cardColors(containerColor = Color.Transparent),
            elevation = CardDefaults.cardElevation(defaultElevation = 0.dp)
        ) {
            Column(
                modifier = Modifier.padding(20.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                Text(
                    text = "Sign In to Continue",
                    style = TextStyle(brush = Galaxy.silver, fontSize = 28.sp, fontWeight = FontWeight.Black),
                    modifier = Modifier.fillMaxWidth(),
                    textAlign = androidx.compose.ui.text.style.TextAlign.Center
                )

                AnimatedVisibility(visible = authState.infoMessage != null) {
                    Surface(
                        color = MaterialTheme.colorScheme.secondaryContainer,
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            modifier = Modifier.padding(12.dp),
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                            verticalAlignment = Alignment.Top
                        ) {
                            Icon(
                                imageVector = Icons.Filled.MarkEmailRead,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.onSecondaryContainer
                            )
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = "Check your email",
                                    style = MaterialTheme.typography.labelLarge,
                                    color = MaterialTheme.colorScheme.onSecondaryContainer
                                )
                                Text(
                                    text = authState.infoMessage.orEmpty(),
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSecondaryContainer
                                )
                            }
                            IconButton(
                                onClick = onClearInfo,
                                modifier = Modifier.size(28.dp)
                            ) {
                                Icon(Icons.Filled.Close, contentDescription = "Dismiss", modifier = Modifier.size(16.dp))
                            }
                        }
                    }
                }

                AnimatedVisibility(visible = authState.error != null) {
                    Surface(
                        color = MaterialTheme.colorScheme.errorContainer,
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            modifier = Modifier.padding(12.dp),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(
                                imageVector = Icons.Filled.ErrorOutline,
                                contentDescription = "Login error",
                                tint = MaterialTheme.colorScheme.onErrorContainer
                            )
                            Text(
                                text = authState.error.orEmpty(),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onErrorContainer,
                                modifier = Modifier.weight(1f)
                            )
                        }
                    }
                }

                OutlinedTextField(
                    value = identifier,
                    onValueChange = {
                        identifier = it
                        onClearError()
                    },
                    label = { Text("Email or User ID") },
                    leadingIcon = { Icon(Icons.Filled.Person, contentDescription = null) },
                    singleLine = true,
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedContainerColor = Color(0x99101936), unfocusedContainerColor = Color(0x99101936),
                        focusedBorderColor = Galaxy.Purple, unfocusedBorderColor = Galaxy.Purple.copy(alpha = 0.55f),
                        focusedTextColor = Galaxy.Text, unfocusedTextColor = Galaxy.Text, cursorColor = Galaxy.Gold,
                        focusedLabelColor = Galaxy.Gold, unfocusedLabelColor = Galaxy.Muted,
                        focusedLeadingIconColor = Galaxy.Gold, unfocusedLeadingIconColor = Color(0xFFC9A6FF),
                        focusedTrailingIconColor = Galaxy.Text, unfocusedTrailingIconColor = Galaxy.Text
                    ),
                    shape = RoundedCornerShape(50),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("identifier_input")
                )

                OutlinedTextField(
                    value = password,
                    onValueChange = {
                        password = it
                        onClearError()
                    },
                    label = { Text("Password") },
                    leadingIcon = { Icon(Icons.Filled.Lock, contentDescription = null) },
                    trailingIcon = {
                        IconButton(onClick = { showPassword = !showPassword }) {
                            Icon(
                                imageVector = if (showPassword) Icons.Filled.VisibilityOff else Icons.Filled.Visibility,
                                contentDescription = if (showPassword) "Hide password" else "Show password"
                            )
                        }
                    },
                    visualTransformation = if (showPassword) VisualTransformation.None else PasswordVisualTransformation(),
                    singleLine = true,
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedContainerColor = Color(0x99101936), unfocusedContainerColor = Color(0x99101936),
                        focusedBorderColor = Galaxy.Purple, unfocusedBorderColor = Galaxy.Purple.copy(alpha = 0.55f),
                        focusedTextColor = Galaxy.Text, unfocusedTextColor = Galaxy.Text, cursorColor = Galaxy.Gold,
                        focusedLabelColor = Galaxy.Gold, unfocusedLabelColor = Galaxy.Muted,
                        focusedLeadingIconColor = Galaxy.Gold, unfocusedLeadingIconColor = Color(0xFFC9A6FF),
                        focusedTrailingIconColor = Galaxy.Text, unfocusedTrailingIconColor = Galaxy.Text
                    ),
                    shape = RoundedCornerShape(50),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("password_input")
                )

                val countModel = LocalAppViewModel.current
                val registered = rememberLive("userCount") { countModel.account.observeUserCount() }.data
                if (registered != null && registered > 0L) {
                    Text(
                        "\uD83D\uDC65 $registered registered users",
                        style = MaterialTheme.typography.labelLarge,
                        color = Galaxy.Text,
                        modifier = Modifier.fillMaxWidth(),
                        textAlign = androidx.compose.ui.text.style.TextAlign.Center
                    )
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    TextButton(
                        onClick = { showForgotDialog = true },
                        modifier = Modifier.testTag("forgot_password_button")
                    ) {
                        Text("Forgot Password?", color = Color(0xFFC9A6FF))
                    }

                    TextButton(
                        onClick = { showRegisterDialog = true },
                        modifier = Modifier.testTag("open_register_button")
                    ) {
                        Text("Create Account", color = Color(0xFFC9A6FF))
                    }
                }

                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(58.dp)
                        .clip(RoundedCornerShape(50))
                        .background(Galaxy.purpleButton)
                        .waterFeel()
                        .border(2.dp, Brush.horizontalGradient(listOf(Galaxy.Gold, Color(0xFFC9A6FF), Galaxy.Gold)), RoundedCornerShape(50))
                        .clickable(enabled = !authState.isLoading) { onLogin(identifier, password) }
                        .testTag("login_button"),
                    contentAlignment = Alignment.Center
                ) {
                    if (authState.isLoading) {
                        LoadingSpinner(Modifier.size(22.dp), Color.White)
                    } else {
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                            Icon(Icons.Filled.Login, contentDescription = null, tint = Color.White)
                            Text("Login", color = Color.White, fontWeight = FontWeight.Bold, fontSize = 20.sp)
                        }
                    }
                }

                val googleVm = LocalAppViewModel.current
                val googleContext = androidx.compose.ui.platform.LocalContext.current
                OutlinedButton(
                    onClick = { googleVm.googleSignIn(googleContext) },
                    enabled = !authState.isLoading,
                    modifier = Modifier.fillMaxWidth().height(52.dp).testTag("google_sign_in_button"),
                    shape = RoundedCornerShape(50)
                ) { Text("G  Continue with Google", color = Galaxy.Text, fontWeight = FontWeight.Bold) }
            }
        }

        val pendingGoogle = LocalAppViewModel.current.pendingGoogle.collectAsStateWithLifecycle().value
        if (pendingGoogle != null) GoogleSetupDialog(pendingGoogle)

        if (savedAccounts.isNotEmpty()) {
            Spacer(Modifier.height(14.dp))
            Column(
                modifier = Modifier.fillMaxWidth().widthIn(max = 540.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Text("IDs saved on this phone", style = MaterialTheme.typography.titleSmall)
                savedAccounts.forEach { account ->
                    PersonRow(
                        name = account.name,
                        subtitle = accountSubtitle(account),
                        onClick = { if (!authState.isLoading) onSelectAccount(account.uid) }
                    )
                }
            }
        }
        Spacer(Modifier.height(10.dp))
        Image(
            painter = painterResource(id = R.drawable.login_bottom),
            contentDescription = null,
            contentScale = ContentScale.FillWidth,
            modifier = Modifier.fillMaxWidth().widthIn(max = 540.dp)
                .graphicsLayer { compositingStrategy = androidx.compose.ui.graphics.CompositingStrategy.Offscreen }
                .drawWithContent {
                    drawContent()
                    drawRect(
                        Brush.verticalGradient(0f to Color.Transparent, 0.25f to Color.Black),
                        blendMode = androidx.compose.ui.graphics.BlendMode.DstIn
                    )
                }
        )
    }

    if (showForgotDialog) {
        var resetInput by remember { mutableStateOf(identifier) }
        AlertDialog(
            onDismissRequest = { showForgotDialog = false },
            icon = { Icon(Icons.Filled.LockReset, contentDescription = null) },
            title = { Text("Forgot Password?") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text(
                        "Enter your account email. A password reset link will be sent to it.",
                        style = MaterialTheme.typography.bodySmall
                    )
                    OutlinedTextField(
                        value = resetInput,
                        onValueChange = { resetInput = it },
                        label = { Text("Email") },
                        singleLine = true,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("forgot_identifier_input")
                    )
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        onForgotPassword(resetInput)
                        showForgotDialog = false
                    },
                    modifier = Modifier.testTag("send_temp_password_button")
                ) {
                    Text("Send Reset Link")
                }
            },
            dismissButton = {
                TextButton(onClick = { showForgotDialog = false }) { Text("Cancel") }
            }
        )
    }

    if (showRegisterDialog) {
        var name by remember { mutableStateOf("") }
        var userId by remember { mutableStateOf("") }
        var userIdFree by remember { mutableStateOf(false) }
        var email by remember { mutableStateOf("") }
        var idLogin by remember { mutableStateOf(false) }
        var regPass by remember { mutableStateOf("") }
        // Set once the person types an ID of their own; suggestions stop then
        var ownId by remember { mutableStateOf(false) }
        var another by remember { mutableIntStateOf(0) }
        var costume by remember { mutableIntStateOf(0) }
        var gender by remember { mutableStateOf("") }
        var referral by remember { mutableStateOf("") }
        val viewModel = LocalAppViewModel.current
        val base = UserIds.suggestionBase(email, name)

        LaunchedEffect(base, ownId, another) {
            if (ownId) return@LaunchedEffect
            if (base.isEmpty()) {
                userId = ""
                return@LaunchedEffect
            }
            delay(900) // wait until typing pauses
            var candidate = ""
            for (attempt in 1..6) {
                candidate = (base.ifEmpty { "user" }) + (100..9999).random()
                val found = viewModel.account.findUserId(candidate)
                // Stop at a free ID; without internet the field below shows the problem
                if (found.isFailure || found.getOrNull() == null) break
            }
            userId = candidate
        }

        AlertDialog(
            onDismissRequest = { showRegisterDialog = false },
            title = { Text("Create New Account") },
            text = {
                Column(
                    modifier = Modifier.verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    OutlinedTextField(
                        value = name,
                        onValueChange = { text ->
                            name = text.filter { UserNames.isAllowed(it) }.take(UserNames.MAX_LENGTH)
                        },
                        label = { Text("Name") },
                        isError = name.isNotEmpty() && UserNames.problem(name) != null,
                        supportingText = { Text(UserNames.HELP) },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    OutlinedTextField(
                        value = email,
                        onValueChange = { email = it },
                        label = { Text("Email (optional)") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Email),
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    if (email.isBlank()) {
                        Text(
                            "Without an email, the account cannot be recovered if you forget the password.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.error
                        )
                    } else {
                        SwitchRow("Also log in with User ID", idLogin) { idLogin = it }
                        Text(
                            "If on, someone who knows your User ID could find your email by technical means.",
                            style = MaterialTheme.typography.bodySmall
                        )
                    }
                    UserIdField(
                        value = userId,
                        onValueChange = {
                            ownId = true
                            userId = it
                        }
                    ) { userIdFree = it }
                    Text(
                        "A User ID is made for you. You can change it now.",
                        style = MaterialTheme.typography.bodySmall
                    )
                    TextButton(
                        onClick = {
                            ownId = false
                            another++
                        },
                        enabled = base.isNotEmpty()
                    ) { Text("Suggest another User ID") }
                    OutlinedTextField(
                        value = referral,
                        onValueChange = { referral = it.filter { c -> c.code < 128 && !c.isWhitespace() }.take(20) },
                        label = { Text("Referral User ID (optional)") },
                        supportingText = { Text("The User ID of the person who invited you. They get 1 coin.") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    Text("Gender", style = MaterialTheme.typography.titleSmall)
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        listOf("male" to "Male", "female" to "Female").forEach { (key, label) ->
                            FilterChip(
                                selected = gender == key,
                                onClick = { gender = key; costume = 0 },
                                label = { Text(label) }
                            )
                        }
                    }
                    Text("Choose your free costume", style = MaterialTheme.typography.titleSmall)
                    Text(
                        "It is free and cannot be changed later. You can also skip it and choose it later in Avatar.",
                        style = MaterialTheme.typography.bodySmall
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        for (number in com.example.domain.AvatarLooks.forGender(gender)) {
                            val picked = costume == number
                            Card(
                                modifier = Modifier.width(78.dp).clickable { costume = if (picked) 0 else number },
                                shape = RoundedCornerShape(14.dp),
                                border = BorderStroke(if (picked) 3.dp else 1.dp, if (picked) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outline)
                            ) {
                                AvatarImage(
                                    com.example.domain.AvatarLooks.builtin(number), "", "Costume $number",
                                    Modifier.padding(4.dp).fillMaxWidth().height(110.dp)
                                )
                            }
                        }
                    }
                    OutlinedTextField(
                        value = regPass,
                        onValueChange = { regPass = it },
                        label = { Text("Password (8+ chars, 1 Cap, 1 Num)") },
                        visualTransformation = PasswordVisualTransformation(),
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        onRegister(name, userId, email, regPass, idLogin, costume, gender, referral)
                        showRegisterDialog = false
                    },
                    enabled = userIdFree && UserNames.problem(name) == null && regPass.isNotEmpty() && gender.isNotEmpty(),
                    modifier = Modifier.testTag("confirm_register_button")
                ) {
                    Text("Sign Up")
                }
            },
            dismissButton = {
                TextButton(onClick = { showRegisterDialog = false }) { Text("Cancel") }
            }
        )
    }
}


/** First Google sign-in: the person picks the name, Username, gender and free costume. */
@Composable
private fun GoogleSetupDialog(user: com.example.data.remote.CloudUser) {
    val viewModel = LocalAppViewModel.current
    var name by remember { mutableStateOf(user.name.filter { UserNames.isAllowed(it) }.take(UserNames.MAX_LENGTH)) }
    var userId by remember { mutableStateOf("") }
    var userIdFree by remember { mutableStateOf(false) }
    var gender by remember { mutableStateOf("") }
    var costume by remember { mutableIntStateOf(0) }
    var referral by remember { mutableStateOf("") }
    LaunchedEffect(Unit) {
        val base = UserIds.suggestionBase(user.email, user.name).ifEmpty { "user" }
        for (attempt in 1..6) {
            val candidate = base + (100..9999).random()
            userId = candidate
            val found = viewModel.account.findUserId(candidate)
            if (found.isFailure || found.getOrNull() == null) break
        }
    }
    AlertDialog(
        onDismissRequest = {},
        title = { Text("Welcome! Set up your account") },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(
                    value = name,
                    onValueChange = { t -> name = t.filter { UserNames.isAllowed(it) }.take(UserNames.MAX_LENGTH) },
                    label = { Text("Name") },
                    isError = name.isNotEmpty() && UserNames.problem(name) != null,
                    supportingText = { Text("Your Google name is filled in. You can change it.") },
                    singleLine = true, modifier = Modifier.fillMaxWidth()
                )
                UserIdField(value = userId, onValueChange = { userId = it }) { userIdFree = it }
                Text("No spaces. Letters of both cases, digits and - _ = . allowed. Anwar and anwar count as the same name.", style = MaterialTheme.typography.bodySmall)
                OutlinedTextField(
                    value = referral,
                    onValueChange = { referral = it.filter { c -> c.code < 128 && !c.isWhitespace() }.take(20) },
                    label = { Text("Referral User ID (optional)") },
                    singleLine = true, modifier = Modifier.fillMaxWidth()
                )
                Text("Gender", style = MaterialTheme.typography.titleSmall)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    listOf("male" to "Male", "female" to "Female").forEach { (key, label) ->
                        FilterChip(selected = gender == key, onClick = { gender = key; costume = 0 }, label = { Text(label) })
                    }
                }
                Text("Choose your free costume", style = MaterialTheme.typography.titleSmall)
                Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    for (number in com.example.domain.AvatarLooks.forGender(gender)) {
                        val picked = costume == number
                        Card(
                            modifier = Modifier.width(78.dp).clickable { costume = if (picked) 0 else number },
                            shape = RoundedCornerShape(14.dp),
                            border = BorderStroke(if (picked) 3.dp else 1.dp, if (picked) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outline)
                        ) {
                            AvatarImage(com.example.domain.AvatarLooks.builtin(number), "", "Costume $number", Modifier.padding(4.dp).fillMaxWidth().height(110.dp))
                        }
                    }
                }
            }
        },
        confirmButton = {
            Button(
                onClick = { viewModel.finishGoogleSetup(name, userId, gender, costume, referral) },
                enabled = userIdFree && UserNames.problem(name) == null && gender.isNotEmpty()
            ) { Text("Continue") }
        },
        dismissButton = { TextButton(onClick = { viewModel.cancelGoogleSetup() }) { Text("Cancel") } }
    )
}
