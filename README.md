# supernova

**MYSTRIX Supernova Veil 1.1.0**

Mod independiente para Minecraft Java 1.21.1, Fabric y Java 21. No requiere Ruleta.

## Descargar

- [JAR de cliente y partida individual](dist/supernovaveil-fabric-1.21.1-1.1.0-client.jar)
- [JAR de servidor dedicado](dist/supernovaveil-fabric-1.21.1-1.1.0-server.jar)
- [Fabric API 0.116.15+1.21.1](dist/fabric-api-0.116.15+1.21.1.jar)
- [Veil MYSTRIX 4.5.0+mystrix.1](libs/veil-fabric-1.21.1-4.5.0+mystrix.1.jar)

## Instalar

Cliente: unicamente el JAR con sufijo -client, Fabric API y Veil MYSTRIX 4.5.0+mystrix.1. En partida individual ese JAR incluye la logica del servidor integrado.
Servidor dedicado: unicamente el JAR con sufijo -server y Fabric API. Ese JAR no requiere Veil ni contiene clases de render. Los jugadores necesitan el JAR cliente y Veil. No instalar ambos JAR en la misma carpeta mods.

Los comandos /supernova y /supernovaveil usan nivel OP 2. /supernovaveil es el alias propio para evitar la colision del comando con otros mods. Si conservas Ruleta, usa /supernovaveil estrella, /supernovaveil explotar, etc.

## Comandos

- /supernova estrella [radio angular 1..30 grados]: mira hacia donde quieras colocarla. La direccion queda fija y no sigue la camara. Radio por defecto 7 grados.
- /supernova explotar: colapso de 10 segundos; explosion y musica arrancan juntas, con sacudida.
- /supernova iniciar [grados]: crea y comienza el colapso directamente.
- /supernova detener (alias eliminar, stop): corta el evento, sus audios y su sacudida.
- /supernova estado: direccion, radio y fase.
- /supernova tiempos <colapso 1..60> <explosion 5..180>: segundos para las estrellas nuevas. Predeterminado 10 / 70. El audio original de colapso dura 10 segundos y no se estira al cambiar este valor.

Un evento por dimension; crear otro reemplaza el anterior. Los jugadores que entran reciben el estado. La musica de entrada tardia comienza al recibir el evento (sin seek de streaming). El evento vive durante la sesion del servidor y no se persiste al reiniciar. Efecto visual, sin dano ni destruccion de bloques.

La supernova se compone sobre los pixeles del cielo despues del mundo, sin reemplazar el sky. Ademas, una luz direccional deferred de Veil ilumina las superficies desde la direccion fija de la estrella: calida en reposo y colapso, blanca al explotar y rosa/turquesa durante la expansion. Usa albedo y normales del renderer y oclusion por bloques del fork. La luz se elimina al detener, expirar, cambiar de dimension o desconectarse. La oclusion por voxeles tiene alcance local alrededor de la camara; no equivale a sombras globales de distancia ilimitada. El terreno mantiene oclusion; el destello breve y la sacudida afectan la escena. Un mod que dibuje mas tarde o escriba profundidad en su cielo puede requerir integracion propia.

## Compilar

El wrapper usa Gradle 9.5.1 y Loom 1.17.21: lanzar Gradle con JDK 25, mientras que el codigo emitido y el juego usan Java 21. Con JDK 25 en JAVA_HOME: gradlew.bat build. Los dos JAR se crean en build/libs.

El repositorio incluye la dependencia local de Veil en libs y los dos JAR auxiliares para el entorno de desarrollo. Las dependencias Maven y Minecraft se descargan con Gradle.

Fuentes y recursos derivados: CC BY-NC-SA 4.0; ver LICENSE-ORIGINAL.txt y CREDITS.txt. Veil conserva su LGPLv3.

## Iluminación en Minecraft

Luz direccional sincronizada con el evento: cálida durante el colapso, destello blanco y luz rosa/turquesa durante la expansión. El sistema de Veil utiliza las superficies del mundo y oclusión por bloques alrededor de la cámara.

![Supernova iluminando el mundo](docs/capturas/06-expansion-luz.png)

La comparación nocturna y la limpieza de la luz se describen en [VALIDACION.md](docs/VALIDACION.md). Se incluyen las capturas con la luz desactivada y activada durante la misma fase. No se ha validado Iris ni otros shaderpacks.
