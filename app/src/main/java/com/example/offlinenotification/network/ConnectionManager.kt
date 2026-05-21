package com.example.offlinenotification.network

import com.example.offlinenotification.models.NetworkMessage
import com.google.gson.Gson
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.BufferedReader
import java.io.InputStreamReader
import java.io.PrintWriter
import java.net.ServerSocket
import java.net.Socket

class ConnectionManager {
    private val gson = Gson()
    
    var serverSocket: ServerSocket? = null
    
    fun startServer(port: Int = 0): Int {
        serverSocket = ServerSocket(port)
        return serverSocket!!.localPort
    }

    suspend fun acceptConnection(): Socket? = withContext(Dispatchers.IO) {
        try {
            serverSocket?.accept()
        } catch (e: Exception) {
            null
        }
    }

    suspend fun connectToServer(ip: String, port: Int): Socket? = withContext(Dispatchers.IO) {
        try {
            Socket(ip, port)
        } catch (e: Exception) {
            null
        }
    }

    suspend fun sendMessage(socket: Socket, message: NetworkMessage) = withContext(Dispatchers.IO) {
        try {
            val writer = PrintWriter(socket.getOutputStream(), true)
            val json = gson.toJson(message)
            writer.println(json)
        } catch (e: Exception) {
            e.printStackTrace()
        }
    }

    suspend fun readMessage(socket: Socket): NetworkMessage? = withContext(Dispatchers.IO) {
        try {
            val reader = BufferedReader(InputStreamReader(socket.getInputStream()))
            val json = reader.readLine()
            if (json != null) {
                gson.fromJson(json, NetworkMessage::class.java)
            } else null
        } catch (e: Exception) {
            null
        }
    }
    
    fun closeServer() {
        try { serverSocket?.close() } catch(e: Exception){}
    }
}
