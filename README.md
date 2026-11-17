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

- /supernova estrella [radio angular 1..30 grados]: crea una estrella ADICIONAL en la direccion de tu mirada (max. 16 por dimension). Cada una recibe un ID.
- /supernova listar: muestra todas las estrellas con su ID, radio y fase.
- /supernova explotar <id>: detona solo la estrella indicada. Sin ID, detona la ultima estrella que aun no ha explotado.
- /supernova iniciar [grados]: crea una estrella adicional y comienza su colapso directamente.
- /supernova detener <id> (alias eliminar, stop): elimina una sola estrella. Sin ID, elimina TODAS las estrellas de la dimension.
- /supernova estado: alias de listar.
- /supernova tiempos <colapso 1..60> <explosion 5..180>: segundos para las estrellas nuevas. Predeterminado 10 / 70. El audio original de colapso dura 10 segundos y no se estira al cambiar este valor.

Hasta 16 estrellas independientes por dimension; crear otra NO reemplaza a las existentes. La representacion comparte un unico pase de Veil y el shader calcula como maximo una superficie detallada por pixel. La estrella que inicio mas recientemente su detonacion controla el sonido, la sacudida y la luz direccional; las demas se animan y explotan individualmente. Los jugadores que entran reciben el estado. La musica de entrada tardia comienza al recibir el evento (sin seek de streaming). Todas las pistas de este mod se reproducen en la categoria MASTER; el volumen de Musica no controla estos sonidos. El evento vive durante la sesion del servidor y no se persiste al reiniciar. Efecto visual, sin dano ni destruccion de bloques.

La supernova se compone sobre los pixeles del cielo despues del mundo, sin reemplazar el sky. La detonacion incorpora plasma turbulento, bordes deformados, corona irregular y dos frentes expansivos en el cielo; su radio ya no es una simple ampliacion uniforme. Un destello de exposicion breve se activa al mirar directamente el centro visible durante la compresion y justo al iniciar la detonacion. Al apartar la mirada o quedar oculto el centro por terreno, no se blanquea la pantalla. Los pulsos de luz sobre las superficies se sincronizan desde la luz direccional deferred de Veil. Ademas, una luz direccional deferred de Veil ilumina las superficies desde la direccion fija de la estrella: calida en reposo y colapso, blanca al explotar y rosa/turquesa durante la expansion. Usa albedo y normales del renderer y oclusion por bloques del fork. La luz se elimina al detener, expirar, cambiar de dimension o desconectarse. La oclusion por voxeles tiene alcance local alrededor de la camara; no equivale a sombras globales de distancia ilimitada. El terreno mantiene oclusion; el destello breve y la sacudida afectan la escena. Un mod que dibuje mas tarde o escriba profundidad en su cielo puede requerir integracion propia.

## Rendimiento de la explosion

La superficie naranja de la estrella conserva sus 5 octavas originales y sus texturas sin cambios. Solo la explosion rosa/turquesa usa por defecto 4 octavas para la capa de grano de 5, y 5 muestras volumetricas en lugar de 6. La composicion sigue en un UNICO postprocesado Veil. Se eliminaron los arcos magneticos sueltos y las prominencias que aparecian como circulos flotantes lejos de la estrella.

Opciones de Java del CLIENTE (antes de iniciar Minecraft):

- `-Dsupernovaveil.blastOctaves=5 -Dsupernovaveil.gasSteps=6`: restaura la calidad original de la explosion (mas carga GPU).
- `-Dsupernovaveil.blastOctaves=4 -Dsupernovaveil.gasSteps=5`: ajustes equilibrados predeterminados.
- `-Dsupernovaveil.blastOctaves=3 -Dsupernovaveil.gasSteps=3`: prioridad FPS; reduce detalle fino en la explosion.

No se han medido FPS ni compilado estos cambios: se requiere prueba ingame, particularmente con AMD y varias supernovas. Los JAR de la carpeta `dist/` no incluyen estas modificaciones hasta compilar el proyecto.

## Suavidad visual y sincronizacion

- La aparicion de una estrella usa una curva `smoothstep` de ~0.6 segundos en lugar de un desvanecimiento lineal de 1.5 segundos: se revela mas pronto, sin aparecer de golpe.
- Cada snapshot de red ajusta el objetivo del reloj, pero las correcciones pequenas se distribuyen progresivamente entre ticks del cliente. Esto evita saltos de fase cada cinco segundos; tambien mantiene sincronizados el postshader, la iluminacion y la sacudida.
- Si una estrella se crea en la misma direccion que otra, la nueva no oculta inmediatamente la antigua mientras es casi transparente. Se mantiene la evaluacion de una sola superficie por pixel.
- El temblor adicional del postshader tiene frecuencias mas bajas para evitar aliasing perceptible cuando la explosion limita los FPS.
- El cambio entre estrellas en una misma dimension ya no destruye y recrea la luz de Veil: se actualiza la direccion de la luz existente.

Estos cambios son de tiempo/transicion, NO certifican 60 FPS: si la GPU continua al 100 % durante la explosion se necesita un perfil GPU y ajustar `-Dsupernovaveil.blastOctaves` / `-Dsupernovaveil.gasSteps` segun la tarjeta.

## Quasar / recursos antiguos

El proyecto ya no genera las particulas `supernovaveil:supernova_rain`. Desde esta revision, Gradle excluye los directorios Quasar antiguos de los recursos procesados y de los JAR de distribucion, aun si quedaron archivos de una compilacion incremental anterior. **La exclusion no puede arreglar un JAR antiguo instalado**, ni un resource pack externo.

Si Veil muestra `Registry is already frozen ... supernovaveil:supernova_rain`, revisa los mods y packs de tu instancia, incluyendo `run-lighting/mods`; retira la version antigua de Supernova y usa el JAR de `build/libs` generado desde esta rama. Los JAR precompilados de `dist/` no se actualizan al modificar el codigo fuente. `Loaded 0 quasar particles` es normal mientras Supernova ya no usa Quasar.

## Compilar

El wrapper usa Gradle 9.5.1 y Loom 1.17.21: lanzar Gradle con JDK 25, mientras que el codigo emitido y el juego usan Java 21. Con JDK 25 en JAVA_HOME: gradlew.bat build. Los dos JAR se crean en build/libs.

El repositorio incluye la dependencia local de Veil en libs y los dos JAR auxiliares para el entorno de desarrollo. Las dependencias Maven y Minecraft se descargan con Gradle.

Fuentes y recursos derivados: CC BY-NC-SA 4.0; ver LICENSE-ORIGINAL.txt y CREDITS.txt. Veil conserva su LGPLv3.

## Iluminación en Minecraft

Luz direccional sincronizada con el evento: cálida durante el colapso, destello blanco y luz rosa/turquesa durante la expansión. El sistema de Veil utiliza las superficies del mundo y oclusión por bloques alrededor de la cámara.

![Supernova iluminando el mundo](docs/capturas/06-expansion-luz.png)

La comparación nocturna y la limpieza de la luz se describen en [VALIDACION.md](docs/VALIDACION.md). Se incluyen las capturas con la luz desactivada y activada durante la misma fase. No se ha validado Iris ni otros shaderpacks.

## Cambios cinematograficos (rama de desarrollo)

- El destello que deslumbra depende de hacia donde mira el jugador y de que el centro no este oculto por bloques. No hay fundido blanco global por la explosion.
- Al detonarse aparecen dos frentes luminosos en el cielo y un plasma con superficie y corona irregulares, ademas de pulsos de luz deferred en el mundo.
- Todos los audios usan el volumen MASTER. La temporizacion, comandos, paquetes y ausencia de dano/destruccion permanecen igual.
- El frente expansivo es un efecto angular del cielo, **no** una simulacion fisica de onda de choque sobre el terreno.
- Esta revision debe comprobarse visualmente en Minecraft con el fork MYSTRIX de Veil. No se ha certificado el framerate ni compatibilidad con drivers AMD, Iris o shaderpacks.

## V2 experimental: ruido AMD, volumen y audio

- Los nombres del ruido GLSL tienen prefijo propio (`novaNoise3`, `novaFbm3`, `novaFbm5`), para evitar choques con `noise1` a `noise4` u otros includes.
- Se conserva la paleta y la textura procedural del plasma. La aproximacion celular examina 8 vecinas en vez de 27 y el interior de la explosión gana seis capas de gas con absorcion; son cambios visuales que requieren revision dentro del juego.
- El destello mira la posicion proyectada exacta del nucleo y consulta la profundidad en ese punto, en vez de asumir que siempre esta en el centro de la pantalla.
- La banda sonora mantiene MASTER; hay un silencio de 0.3 s previo al impacto y dos ecos reproducidos a menor tono/volumen usando el mismo archivo `explosion.ogg`.
- La vibracion responde al frente de impacto y se puede reducir junto con el destello mediante argumentos JVM: `-Dsupernovaveil.flash=0.5` y `-Dsupernovaveil.shake=0.5` (0 = desactivado, 1 = valor predeterminado).
- Las ondas actuales son celestes/direccionales y la luz diferida de Veil ilumina el terreno; no se implementa una esfera de colision fisica ni destruccion del mundo.
- **Sin certificacion AMD/GPU ni build local para esta revision:** ejecutar Gradle/CI y verificar shaders en AMD y NVIDIA antes de fusionar.

## V2.1 experimental — textura cinematografica

- El gradiente procedural `novaNoise3` ahora utiliza interpolacion quintica C2 y hash de gradientes con funciones propias, sin usar los nombres GLSL reservados `noise2` o `noise3`. Las octavas de `novaFbm3` y `novaFbm5` se rotan para reducir rejillas visibles.
- `novaCellular` evalua ocho vecinos centrados y reduce el jitter: aproximacion rapida que no equivale a Worley exacto.
- Los brillos del cielo se comprimen mediante hombro suave (soft-clip) y un dithering temporal de amplitud 1/255 ayuda a evitar bandas. El terreno no recibe ese tratamiento.
- La superficie del nucleo conserva grietas termicas y relieve de dos muestras; se quitaron los arcos magneticos desligados de la estrella. La explosion mantiene chorros asimetricos y carriles oscuros de polvo violeta.
- La expansion se transforma en nebulosa residual gradualmente, sin eliminar la textura rosa/turquesa.
- Las ondas usan productos en lugar de `pow(x,2.0)` con posibles bases negativas para evitar valores indefinidos en algunos compiladores.
- No existe validacion de imagen o GPU AMD en esta sesion: el shader puede necesitar ajuste de umbrales `smoothstep`, rendimiento y color segun el renderer y driver.

