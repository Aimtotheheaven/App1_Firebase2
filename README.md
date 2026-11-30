# Sistema IoT Bidireccional para Gestión de Residuos Hospitalarios (Unidad 4 - TI3042)

**Asignatura:** Aplicaciones Móviles para IoT (TI3042) — INACAP  
**Autor:** Thomas Alexander Guerra Araya  

## Arquitectura General
Sistema IoT de monitoreo y control remoto de contenedores de residuos hospitalarios que integra:
- **Microcontrolador:** ESP32 DevKit v1 (simulado en Wokwi a 115200 baudios) con sensor ultrasónico `HC-SR04` (nivel de llenado) y servomotor `PWM` de 16 bits (apertura/cierre de tapa).
- **Aplicación Móvil:** App nativa en **Android (Kotlin)** con validación de credenciales mediante hash criptográfico `SHA-256`, verificación de usuario registrado por defecto (`Usuarios/usuario_default`) y arquitectura *Offline-First* mediante `SharedPreferences`.
- **Nube y Seguridad (ISO 27000 / 27001 / OT):** Firebase Realtime Database sobre canales cifrados `HTTPS/TLS`, firmas de integridad `SHA-256` y trazabilidad temporal (`timestamp`).
