package com.example.controlmecanum

import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.waitForUpOrCancellation
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.pointer.pointerInput

// Simplifica la lógica de Presionar (Enviar comando) y Soltar (Enviar Parada 'S')
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput

// Simplifica la lógica de Presionar (Enviar comando) y Soltar (Enviar Parada 'S')
// Usamos PointerEventPass.Initial para capturar el evento antes que otros componentes
fun Modifier.onPressAndRelease(
    onPress: () -> Unit,
    onRelease: () -> Unit
): Modifier = this.pointerInput(Unit) {
    awaitEachGesture {
        // 1. Esperar el primer toque
        awaitFirstDown(requireUnconsumed = false)
        onPress()
        
        // 2. Esperar a que se suelte o se cancele el gesto
        waitForUpOrCancellation()
        onRelease()
    }
}