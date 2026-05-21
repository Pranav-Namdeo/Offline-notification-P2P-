package com.example.offlinenotification

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.viewModels
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.example.offlinenotification.models.ReceiverStatus
import com.example.offlinenotification.ui.DiscoveredReceiver
import com.example.offlinenotification.ui.MainViewModel

class MainActivity : ComponentActivity() {
    private val viewModel: MainViewModel by viewModels()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent {
            MaterialTheme {
                Surface(
                    modifier = Modifier.fillMaxSize(),
                    color = MaterialTheme.colorScheme.background
                ) {
                    var currentScreen by remember { mutableStateOf("home") }

                    when (currentScreen) {
                        "home" -> HomeScreen(
                            onStartSender = { name ->
                                viewModel.myName = name
                                viewModel.startDiscovery()
                                currentScreen = "sender"
                            },
                            onStartReceiver = { name ->
                                viewModel.myName = name
                                viewModel.startServerAndAdvertise()
                                currentScreen = "receiver"
                            }
                        )
                        "sender" -> SenderScreen(viewModel)
                        "receiver" -> ReceiverScreen(viewModel)
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun HomeScreen(onStartSender: (String) -> Unit, onStartReceiver: (String) -> Unit) {
    var name by remember { mutableStateOf("") }

    Column(
        modifier = Modifier.fillMaxSize().padding(16.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center
    ) {
        Text("Offline Notification", style = MaterialTheme.typography.headlineMedium)
        Spacer(modifier = Modifier.height(32.dp))
        
        OutlinedTextField(
            value = name,
            onValueChange = { name = it },
            label = { Text("Enter your name") },
            modifier = Modifier.fillMaxWidth()
        )
        
        Spacer(modifier = Modifier.height(16.dp))
        
        Button(
            onClick = { onStartSender(name) },
            enabled = name.isNotBlank(),
            modifier = Modifier.fillMaxWidth()
        ) {
            Text("Start as Sender")
        }
        
        Spacer(modifier = Modifier.height(8.dp))
        
        Button(
            onClick = { onStartReceiver(name) },
            enabled = name.isNotBlank(),
            modifier = Modifier.fillMaxWidth()
        ) {
            Text("Start as Receiver")
        }
    }
}

@Composable
fun SenderScreen(viewModel: MainViewModel) {
    val receivers by viewModel.discoveredReceivers.collectAsState()

    Column(modifier = Modifier.fillMaxSize().padding(16.dp)) {
        Text("Discovered Receivers", style = MaterialTheme.typography.headlineSmall)
        Spacer(modifier = Modifier.height(16.dp))

        LazyColumn {
            items(receivers) { receiver ->
                ReceiverItem(
                    receiver = receiver,
                    onSend = { viewModel.sendVerificationRequest(receiver) },
                    onOverrideAccept = { viewModel.markAsVerified(receiver.serviceInfo.serviceName) },
                    onOverrideReject = { viewModel.rejectOverride(receiver.serviceInfo.serviceName) },
                    onMarkVerified = { viewModel.markAsVerified(receiver.serviceInfo.serviceName) }
                )
            }
        }
    }
}

@Composable
fun ReceiverItem(
    receiver: DiscoveredReceiver,
    onSend: () -> Unit,
    onOverrideAccept: () -> Unit,
    onOverrideReject: () -> Unit,
    onMarkVerified: () -> Unit
) {
    Card(modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp)) {
        Column(modifier = Modifier.padding(16.dp)) {
            Text(receiver.serviceInfo.serviceName, style = MaterialTheme.typography.titleMedium)
            Text("Status: ${receiver.status.name}")

            Spacer(modifier = Modifier.height(8.dp))

            when (receiver.status) {
                ReceiverStatus.NOT_SENT -> {
                    Button(onClick = onSend) { Text("Send Verification Request") }
                }
                ReceiverStatus.PENDING -> {
                    Button(onClick = onMarkVerified) { Text("Mark as Verified") }
                }
                ReceiverStatus.OVERRIDE_REQUESTED -> {
                    Row {
                        Button(onClick = onOverrideAccept) { Text("Accept Verify") }
                        Spacer(modifier = Modifier.width(8.dp))
                        OutlinedButton(onClick = onOverrideReject) { Text("Reject") }
                    }
                }
                ReceiverStatus.VERIFIED -> {
                    Text("Successfully Verified!", color = MaterialTheme.colorScheme.primary)
                }
                ReceiverStatus.REJECTED -> {
                    Text("Override Rejected. Waiting for receiver to type code...")
                    Spacer(modifier = Modifier.height(8.dp))
                    Button(onClick = onMarkVerified) { Text("Mark as Verified") }
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ReceiverScreen(viewModel: MainViewModel) {
    val state by viewModel.receiverState.collectAsState()
    val senderName by viewModel.currentSenderName.collectAsState()
    var codeInput by remember { mutableStateOf("") }

    Column(
        modifier = Modifier.fillMaxSize().padding(16.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center
    ) {
        when (state) {
            ReceiverStatus.NOT_SENT -> {
                Text("Waiting for requests on the network...")
            }
            ReceiverStatus.PENDING, ReceiverStatus.OVERRIDE_REQUESTED, ReceiverStatus.REJECTED -> {
                Text("Verification Request from:", style = MaterialTheme.typography.bodyLarge)
                Text(senderName, style = MaterialTheme.typography.headlineLarge)
                Spacer(modifier = Modifier.height(24.dp))

                if (state == ReceiverStatus.REJECTED) {
                    Text("Sender rejected your override request. You MUST type the code.", color = MaterialTheme.colorScheme.error)
                    Spacer(modifier = Modifier.height(8.dp))
                } else if (state == ReceiverStatus.OVERRIDE_REQUESTED) {
                    Text("Waiting for sender's response... You can still type the code to verify manually.", color = MaterialTheme.colorScheme.secondary)
                    Spacer(modifier = Modifier.height(8.dp))
                }

                OutlinedTextField(
                    value = codeInput,
                    onValueChange = { codeInput = it },
                    label = { Text("Secret Code") },
                    modifier = Modifier.fillMaxWidth()
                )
                Spacer(modifier = Modifier.height(16.dp))
                
                Button(
                    onClick = { viewModel.submitCode(codeInput) },
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text("Verify")
                }

                if (state != ReceiverStatus.OVERRIDE_REQUESTED) {
                    Spacer(modifier = Modifier.height(16.dp))
                    TextButton(onClick = { viewModel.askSenderToVerify() }) {
                        Text("Ask Sender to Verify")
                    }
                }
            }
            ReceiverStatus.VERIFIED -> {
                Text("Verified!", style = MaterialTheme.typography.headlineLarge, color = MaterialTheme.colorScheme.primary)
                Text("You have successfully verified with $senderName.")
            }
        }
    }
}
