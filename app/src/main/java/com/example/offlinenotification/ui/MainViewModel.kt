package com.example.offlinenotification.ui

import android.app.Application
import android.net.nsd.NsdServiceInfo
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.offlinenotification.models.MessageType
import com.example.offlinenotification.models.NetworkMessage
import com.example.offlinenotification.models.ReceiverStatus
import com.example.offlinenotification.network.ConnectionManager
import com.example.offlinenotification.network.NsdHelper
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.net.Socket

data class DiscoveredReceiver(
    val serviceInfo: NsdServiceInfo,
    val status: ReceiverStatus = ReceiverStatus.NOT_SENT,
    val socket: Socket? = null
)

class MainViewModel(application: Application) : AndroidViewModel(application) {
    private val nsdHelper = NsdHelper(application)
    private val connectionManager = ConnectionManager()
    
    var myName = ""
    
    private val _discoveredReceivers = MutableStateFlow<List<DiscoveredReceiver>>(emptyList())
    val discoveredReceivers = _discoveredReceivers.asStateFlow()

    // Receiver State
    private val _receiverState = MutableStateFlow(ReceiverStatus.NOT_SENT)
    val receiverState = _receiverState.asStateFlow()
    
    private val _currentSenderName = MutableStateFlow("")
    val currentSenderName = _currentSenderName.asStateFlow()

    private var activeReceiverSocket: Socket? = null

    override fun onCleared() {
        super.onCleared()
        nsdHelper.tearDown()
        connectionManager.closeServer()
    }

    // --- SENDER LOGIC ---
    fun startDiscovery() {
        nsdHelper.onServiceDiscovered = { serviceInfo ->
            _discoveredReceivers.update { list ->
                if (list.none { it.serviceInfo.serviceName == serviceInfo.serviceName }) {
                    list + DiscoveredReceiver(serviceInfo)
                } else list
            }
        }
        nsdHelper.discoverServices()
    }

    fun sendVerificationRequest(receiver: DiscoveredReceiver) {
        viewModelScope.launch(Dispatchers.IO) {
            val ip = receiver.serviceInfo.host?.hostAddress ?: return@launch
            val port = receiver.serviceInfo.port
            val socket = connectionManager.connectToServer(ip, port) ?: return@launch
            
            updateReceiverStatus(receiver.serviceInfo.serviceName, ReceiverStatus.PENDING, socket)
            
            connectionManager.sendMessage(socket, NetworkMessage(MessageType.VERIFICATION_REQUEST, myName))
            
            // Listen for response
            listenToReceiverSocket(receiver.serviceInfo.serviceName, socket)
        }
    }

    private fun listenToReceiverSocket(serviceName: String, socket: Socket) {
        viewModelScope.launch(Dispatchers.IO) {
            while (true) {
                val response = connectionManager.readMessage(socket) ?: break
                when (response.type) {
                    MessageType.VERIFICATION_RESPONSE -> {
                        if (response.payload == "SUCCESS") {
                            updateReceiverStatus(serviceName, ReceiverStatus.VERIFIED)
                        }
                    }
                    MessageType.OVERRIDE_REQUEST -> {
                        updateReceiverStatus(serviceName, ReceiverStatus.OVERRIDE_REQUESTED)
                    }
                    else -> {}
                }
            }
        }
    }

    fun markAsVerified(serviceName: String) {
        updateReceiverStatus(serviceName, ReceiverStatus.VERIFIED)
        val receiver = _discoveredReceivers.value.find { it.serviceInfo.serviceName == serviceName }
        receiver?.socket?.let { sock ->
            viewModelScope.launch(Dispatchers.IO) {
                connectionManager.sendMessage(sock, NetworkMessage(MessageType.OVERRIDE_RESPONSE, myName, "ACCEPTED"))
            }
        }
    }

    fun rejectOverride(serviceName: String) {
        updateReceiverStatus(serviceName, ReceiverStatus.PENDING)
        val receiver = _discoveredReceivers.value.find { it.serviceInfo.serviceName == serviceName }
        receiver?.socket?.let { sock ->
            viewModelScope.launch(Dispatchers.IO) {
                connectionManager.sendMessage(sock, NetworkMessage(MessageType.OVERRIDE_RESPONSE, myName, "REJECTED"))
            }
        }
    }

    private fun updateReceiverStatus(serviceName: String, status: ReceiverStatus, socket: Socket? = null) {
        _discoveredReceivers.update { list ->
            list.map {
                if (it.serviceInfo.serviceName == serviceName) {
                    it.copy(status = status, socket = socket ?: it.socket)
                } else it
            }
        }
    }

    // --- RECEIVER LOGIC ---
    fun startServerAndAdvertise() {
        viewModelScope.launch(Dispatchers.IO) {
            val port = connectionManager.startServer()
            nsdHelper.registerService(port, myName)
            
            while (true) {
                val socket = connectionManager.acceptConnection() ?: continue
                activeReceiverSocket = socket
                listenToSenderSocket(socket)
            }
        }
    }

    private fun listenToSenderSocket(socket: Socket) {
        viewModelScope.launch(Dispatchers.IO) {
            while (true) {
                val message = connectionManager.readMessage(socket) ?: break
                when (message.type) {
                    MessageType.VERIFICATION_REQUEST -> {
                        _currentSenderName.value = message.senderName
                        _receiverState.value = ReceiverStatus.PENDING
                    }
                    MessageType.OVERRIDE_RESPONSE -> {
                        if (message.payload == "ACCEPTED") {
                            _receiverState.value = ReceiverStatus.VERIFIED
                        } else if (message.payload == "REJECTED") {
                            _receiverState.value = ReceiverStatus.REJECTED // meaning they must type code
                        }
                    }
                    else -> {}
                }
            }
        }
    }

    fun submitCode(code: String) {
        if (code == "aksh didi") {
            _receiverState.value = ReceiverStatus.VERIFIED
            activeReceiverSocket?.let { sock ->
                viewModelScope.launch(Dispatchers.IO) {
                    connectionManager.sendMessage(sock, NetworkMessage(MessageType.VERIFICATION_RESPONSE, myName, "SUCCESS"))
                }
            }
        }
    }

    fun askSenderToVerify() {
        _receiverState.value = ReceiverStatus.OVERRIDE_REQUESTED
        activeReceiverSocket?.let { sock ->
            viewModelScope.launch(Dispatchers.IO) {
                connectionManager.sendMessage(sock, NetworkMessage(MessageType.OVERRIDE_REQUEST, myName))
            }
        }
    }
}
