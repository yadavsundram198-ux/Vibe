package com.vibe.social

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.Query
import com.google.firebase.firestore.ListenerRegistration

data class VibePost(
    val id: String = "",
    val uid: String = "",
    val author: String = "",
    val text: String = "",
    val likes: List<String> = emptyList(),
    val createdAt: Long = 0L
)

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent { VibeApp() }
    }
}

@Composable
fun VibeApp() {
    val auth = remember { FirebaseAuth.getInstance() }
    var user by remember { mutableStateOf(auth.currentUser) }
    var dark by remember { mutableStateOf(true) }
    MaterialTheme(colorScheme = if (dark) darkColorScheme() else lightColorScheme()) {
        Surface(Modifier.fillMaxSize()) {
            if (user == null) {
                AuthScreen(
                    onAuth = { email, password, name, register ->
                        val task = if (register) auth.createUserWithEmailAndPassword(email, password)
                                   else auth.signInWithEmailAndPassword(email, password)
                        task.addOnSuccessListener {
                            user = auth.currentUser
                            if (register && user != null) {
                                FirebaseFirestore.getInstance().collection("users")
                                    .document(user!!.uid).set(mapOf("name" to name, "email" to email))
                            }
                        }
                    }
                )
            } else {
                HomeScreen(
                    uid = user!!.uid,
                    email = user!!.email ?: "",
                    dark = dark,
                    onTheme = { dark = !dark },
                    onLogout = { auth.signOut(); user = null }
                )
            }
        }
    }
}

@Composable
fun AuthScreen(onAuth: (String, String, String, Boolean) -> Unit) {
    var register by remember { mutableStateOf(false) }
    var name by remember { mutableStateOf("") }
    var email by remember { mutableStateOf("") }
    var password by remember { mutableStateOf("") }
    var message by remember { mutableStateOf("") }
    Column(
        Modifier.fillMaxSize().padding(24.dp),
        verticalArrangement = Arrangement.Center,
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Text("VIBE", style = MaterialTheme.typography.displayMedium, fontWeight = FontWeight.Black)
        Text("Connect with everyone", color = MaterialTheme.colorScheme.onSurfaceVariant)
        Spacer(Modifier.height(28.dp))
        if (register) OutlinedTextField(name, { name = it }, label = { Text("Your name") }, modifier = Modifier.fillMaxWidth())
        OutlinedTextField(email, { email = it }, label = { Text("Email") }, modifier = Modifier.fillMaxWidth())
        OutlinedTextField(password, { password = it }, label = { Text("Password") },
            visualTransformation = PasswordVisualTransformation(), modifier = Modifier.fillMaxWidth())
        Spacer(Modifier.height(12.dp))
        Button(
            onClick = {
                message = "Connecting…"
                onAuth(email.trim(), password, name.trim(), register)
            },
            modifier = Modifier.fillMaxWidth()
        ) { Text(if (register) "Create account" else "Login") }
        TextButton(onClick = { register = !register; message = "" }) {
            Text(if (register) "Already have an account? Login" else "New here? Create account")
        }
        if (message.isNotBlank()) Text(message, color = MaterialTheme.colorScheme.error)
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun HomeScreen(uid: String, email: String, dark: Boolean, onTheme: () -> Unit, onLogout: () -> Unit) {
    val db = remember { FirebaseFirestore.getInstance() }
    var posts by remember { mutableStateOf<List<VibePost>>(emptyList()) }
    var draft by remember { mutableStateOf("") }
    var status by remember { mutableStateOf("") }
    var tab by remember { mutableIntStateOf(0) }

    DisposableEffect(Unit) {
        val listener: ListenerRegistration = db.collection("posts")
            .orderBy("createdAt", Query.Direction.DESCENDING)
            .addSnapshotListener { snapshot, error ->
                if (error != null) { status = error.localizedMessage ?: "Could not load posts" }
                else posts = snapshot?.documents?.mapNotNull { doc ->
                    doc.toObject(VibePost::class.java)?.copy(id = doc.id)
                } ?: emptyList()
            }
        onDispose { listener.remove() }
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("VIBE", fontWeight = FontWeight.Black) },
                actions = {
                    IconButton(onClick = onTheme) { Icon(Icons.Default.Brightness6, "Toggle theme") }
                    IconButton(onClick = onLogout) { Icon(Icons.Default.Logout, "Logout") }
                }
            )
        },
        bottomBar = {
            NavigationBar {
                NavigationBarItem(selected = tab == 0, onClick = { tab = 0 }, icon = { Icon(Icons.Default.Home, "Home") }, label = { Text("Home") })
                NavigationBarItem(selected = tab == 1, onClick = { tab = 1 }, icon = { Icon(Icons.Default.Person, "Profile") }, label = { Text("Profile") })
            }
        }
    ) { padding ->
        if (tab == 1) {
            Column(Modifier.padding(padding).fillMaxSize().padding(24.dp)) {
                Text("Your Profile", style = MaterialTheme.typography.headlineMedium)
                Spacer(Modifier.height(12.dp))
                Text(email)
                Text("VIBE member")
            }
        } else {
            LazyColumn(Modifier.padding(padding).fillMaxSize().padding(horizontal = 16.dp)) {
                item {
                    Card(Modifier.fillMaxWidth().padding(vertical = 12.dp), shape = RoundedCornerShape(18.dp)) {
                        Column(Modifier.padding(16.dp)) {
                            Text("Share something", style = MaterialTheme.typography.titleMedium)
                            OutlinedTextField(
                                value = draft, onValueChange = { draft = it },
                                modifier = Modifier.fillMaxWidth(),
                                placeholder = { Text("What's happening?") }
                            )
                            Spacer(Modifier.height(8.dp))
                            Button(
                                onClick = {
                                    if (draft.isNotBlank()) {
                                        val post = hashMapOf(
                                            "uid" to uid, "author" to email.substringBefore("@"),
                                            "text" to draft.trim(), "likes" to emptyList<String>(),
                                            "createdAt" to System.currentTimeMillis()
                                        )
                                        db.collection("posts").add(post)
                                            .addOnSuccessListener { draft = ""; status = "Post shared!" }
                                            .addOnFailureListener { status = it.localizedMessage ?: "Post failed" }
                                    }
                                },
                                modifier = Modifier.align(Alignment.End)
                            ) { Icon(Icons.Default.Send, null); Spacer(Modifier.width(6.dp)); Text("Post") }
                        }
                    }
                    if (status.isNotBlank()) Text(status, color = MaterialTheme.colorScheme.primary)
                }
                items(posts, key = { it.id }) { post ->
                    PostCard(post = post, uid = uid, onLike = {
                        val next = if (post.likes.contains(uid)) post.likes - uid else post.likes + uid
                        db.collection("posts").document(post.id).update("likes", next)
                    })
                }
                if (posts.isEmpty()) item {
                    Text("No posts yet. Be the first to share something!", modifier = Modifier.padding(20.dp))
                }
            }
        }
    }
}

@Composable
fun PostCard(post: VibePost, uid: String, onLike: () -> Unit) {
    Card(Modifier.fillMaxWidth().padding(vertical = 7.dp), shape = RoundedCornerShape(18.dp)) {
        Column(Modifier.padding(16.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Default.AccountCircle, null, modifier = Modifier.size(32.dp))
                Spacer(Modifier.width(8.dp))
                Text(post.author.ifBlank { "VIBE user" }, fontWeight = FontWeight.Bold)
            }
            Spacer(Modifier.height(12.dp))
            Text(post.text, style = MaterialTheme.typography.bodyLarge)
            Spacer(Modifier.height(8.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                TextButton(onClick = onLike) {
                    Icon(if (post.likes.contains(uid)) Icons.Default.Favorite else Icons.Default.FavoriteBorder, null)
                    Spacer(Modifier.width(5.dp))
                    Text("${post.likes.size} Likes")
                }
                Text("Comments coming in the next build", style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
    }
}
