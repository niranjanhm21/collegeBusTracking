package com.example.collegebustracker

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.sp
import com.example.collegebustracker.ui.theme.CollegeBusTrackerTheme
import com.google.firebase.firestore.FirebaseFirestore

class MainActivity : ComponentActivity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()

        setContent {
            CollegeBusTrackerTheme {
                BusScreen()
            }
        }
    }
}

@Composable
fun BusScreen() {

    var busNumber by remember { mutableStateOf("Loading...") }
    var driverName by remember { mutableStateOf("") }
    var latitude by remember { mutableStateOf("") }
    var longitude by remember { mutableStateOf("") }
    var status by remember { mutableStateOf("") }

    LaunchedEffect(Unit) {

        FirebaseFirestore.getInstance()
            .collection("buses")
            .whereEqualTo("busNumber", "BUS001")
            .addSnapshotListener { documents, error ->

                if (error != null) {
                    busNumber = "Error: ${error.message}"
                    return@addSnapshotListener
                }

                if (documents != null && !documents.isEmpty) {

                    val bus = documents.documents[0]

                    busNumber =
                        bus.getString("busNumber") ?: "Unknown"

                    driverName =
                        bus.getString("driverName") ?: "Unknown"

                    latitude =
                        bus.getDouble("latitude")?.toString() ?: "Unknown"

                    longitude =
                        bus.getDouble("longitude")?.toString() ?: "Unknown"

                    status =
                        bus.getString("status") ?: "Unknown"

                } else {
                    busNumber = "Bus not found"
                }
            }
    }

    Column(
        modifier = Modifier.fillMaxSize(),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center
    ) {

        Text(
            text = busNumber,
            fontSize = 28.sp
        )

        Text(
            text = "Driver: $driverName",
            fontSize = 20.sp
        )

        Text(
            text = "Latitude: $latitude",
            fontSize = 18.sp
        )

        Text(
            text = "Longitude: $longitude",
            fontSize = 18.sp
        )

        Text(
            text = "Status: $status",
            fontSize = 18.sp
        )
    }
}