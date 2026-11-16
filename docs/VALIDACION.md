# Validacion 1.1.0

- Compilacion final: BUILD SUCCESSFUL. Minecraft 1.21.1, Java 21; Gradle se lanza con JDK 25.
- JAR cliente: 9 clases, incluidos control de luz y auditoria optativa. Servidor: 3 clases, sin clases cliente, assets ni dependencia Veil.
- Prueba en Minecraft con Veil MYSTRIX 4.5.0+mystrix.1: luz direccional sobre albedo y normales del mundo. Se inspecciono la captura final de expansion y se observaron luz sobre suelo y sombras de los bloques y del techo.
- Capturas tomadas tras terminar el render del mundo, incluyendo el pase de iluminacion. Comparacion de una region fija del terreno con luz desactivada y activada durante la misma fase; resultado y valores en lighting-comparison.json. Los valores son de imagen LDR de 8 bits, no medidas fotometricas.
- Registro SUPERNOVA_LIGHT_AUDIT_COMPLETE lightsAfterStop=0; la luz se elimino tras detener.
- Cambios de color e intensidad comparten el reloj del evento. Una unica luz por cliente, recreada si su handle deja de ser valido y eliminada al limpiar el evento.
- Oclusion local por voxeles del fork (rejilla de 64 bloques por eje alrededor de la camara). No demuestra sombras de alcance ilimitado.
- No se ha validado Iris, shaderpacks, otros cielos/modpacks, GPUs AMD/Intel ni rendimiento/FPS. El servidor mantiene el protocolo state_v1 de 1.0.0; en esta version la nueva funcionalidad es cliente.
