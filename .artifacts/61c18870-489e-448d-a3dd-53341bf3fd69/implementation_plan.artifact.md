# Implementación de Movimientos Horizontales (Strafe)

Este plan reorganiza la interfaz de control para incluir movimientos laterales puros (desplazamiento a la izquierda y derecha sin girar) manteniendo los controles de rotación actuales.

## Proposed Changes

### [Component Name] UI Layout & Commands

#### [MODIFY] [MainActivity.kt](file:///D:/control-mecanum/app/src/main/java/com/example/controlmecanum/MainActivity.kt)
- **Reorganización de la Rejilla (Pad):**
    - Se mantendrá la rejilla 3x3 para los movimientos de **Traslación**.
    - Se añadirán dos nuevos botones en la fila central de la rejilla para el desplazamiento lateral (*strafe*).
    - Se añadirán comandos específicos: `V` (Strafe Izquierda) y `X` (Strafe Derecha).
    - Se moverán los botones de **Rotación** (`L` y `R`) a una fila independiente debajo de la rejilla principal.

**Nueva Distribución de Botones:**

| Fila | Izquierda | Centro | Derecha |
| :--- | :--- | :--- | :--- |
| **Traslación 1** | `↖ (G)` | `↑ (F)` | `↗ (I)` |
| **Traslación 2** | `← (V)` (Strafe) | `STOP (S)` | `→ (X)` (Strafe) |
| **Traslación 3** | `↙ (H)` | `↓ (B)` | `↘ (J)` |
| **Rotación** | `Giro L (L)` | | `Giro R (R)` |

## Verification Plan

### Manual Verification
1.  **Verificación de Logs:** Presionar los nuevos botones laterales y confirmar que el monitor serial muestra `ENVIADO: V (OK)` y `ENVIADO: X (OK)`.
2.  **Verificación de Giros:** Confirmar que los botones de rotación (`L` y `R`) siguen funcionando en su nueva posición.
3.  **Seguridad:** Asegurar que todos los botones nuevos envían la señal de parada `S` al soltarlos.
