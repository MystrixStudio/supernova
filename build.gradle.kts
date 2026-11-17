plugins { id("net.fabricmc.fabric-loom-remap") }
version = property("mod_version")!!
group = "net.mystrix.supernovaveil"
base { archivesName = "supernovaveil-fabric-1.21.1" }
loom {
 splitEnvironmentSourceSets()
 mods { register("supernovaveil") { sourceSet(sourceSets.main.get()); sourceSet(sourceSets.getByName("client")) } }
 runs {
  named("client") {
   runDir("run-lighting")
   programArgs("--username", "Supernova_Test", "--width", "1280", "--height", "720")
   // A bare -PnovaAudit enables the capture audit; -PnovaAudit=false must not.
   val audit = providers.gradleProperty("novaAudit")
   if (audit.isPresent && !audit.get().equals("false", ignoreCase = true)) {
    vmArg("-Dsupernovaveil.audit=true")
    programArgs("--quickPlaySingleplayer", "Supernova-Pruebas")
   }
   // Lightweight diagnostic only; unlike the audit it never captures screenshots.
   if (providers.gradleProperty("novaTraceFrames").map { it.toBoolean() }.getOrElse(false)) {
    vmArg("-Dsupernovaveil.traceFrames=true")
   }
  }
 }
}
dependencies {
 runtimeOnly(fileTree("libs/dev") { include("*.jar") })
 modImplementation(files("libs/veil-fabric-1.21.1-4.5.0+mystrix.1.jar"))
 minecraft("com.mojang:minecraft:${property("minecraft_version")}")
 mappings(loom.officialMojangMappings())
 modImplementation("net.fabricmc:fabric-loader:${property("loader_version")}")
 modImplementation("net.fabricmc.fabric-api:fabric-api:${property("fabric_api_version")}")
}
// Quasar rain was removed from the mod. Keep obsolete pack resources out of
// dev-run processed resources and every distribution JAR, even after incremental builds.
val obsoleteQuasarResources = arrayOf(
 "assets/supernovaveil/quasar/**",
 "assets/supernovaveil/mystrix/quasar/**"
)
tasks.processResources {
 inputs.property("version", project.version)
 filesMatching("fabric.mod.json") { expand("version" to project.version) }
 exclude(*obsoleteQuasarResources)
}

tasks.withType<JavaCompile>().configureEach { options.release = 21; options.encoding = "UTF-8" }
java { sourceCompatibility = JavaVersion.VERSION_21; targetCompatibility = JavaVersion.VERSION_21; withSourcesJar() }
tasks.withType<JavaExec>().configureEach { javaLauncher.set(javaToolchains.launcherFor { languageVersion.set(JavaLanguageVersion.of(21)) }) }

val distributionMetadata by tasks.registering {
 dependsOn(tasks.processResources)
 inputs.file(layout.buildDirectory.file("resources/main/fabric.mod.json"))
 outputs.dir(layout.buildDirectory.dir("distribution-metadata"))
 doLast {
  for (side in listOf("client", "server")) {
   @Suppress("UNCHECKED_CAST")
   val metadata = groovy.json.JsonSlurper().parse(file("build/resources/main/fabric.mod.json")) as MutableMap<String, Any>
   metadata["environment"] = side
   metadata["name"] = "MYSTRIX SupernovaVeil — $side"
   if (side == "server") {
    metadata["entrypoints"] = mapOf("main" to listOf("net.mystrix.supernovaveil.SupernovaVeil"))
    metadata.remove("mixins")
    metadata.remove("suggests")
    @Suppress("UNCHECKED_CAST")
    (metadata["depends"] as MutableMap<String, Any>).remove("veil")
   }
   val directory = layout.buildDirectory.dir("distribution-metadata/$side").get().asFile
   directory.mkdirs()
   directory.resolve("fabric.mod.json").writeText(groovy.json.JsonOutput.prettyPrint(groovy.json.JsonOutput.toJson(metadata)))
  }
 }
}

val clientJar by tasks.registering(Jar::class) {
 dependsOn(tasks.named("remapJar"), distributionMetadata)
 archiveClassifier.set("client")
 from({ zipTree(tasks.named<net.fabricmc.loom.task.RemapJarTask>("remapJar").get().archiveFile.get().asFile) }) {
  exclude("fabric.mod.json")
 }
 from(layout.buildDirectory.dir("distribution-metadata/client"))
}

val serverJar by tasks.registering(Jar::class) {
 dependsOn(tasks.named("remapJar"), distributionMetadata)
 archiveClassifier.set("server")
 from({ zipTree(tasks.named<net.fabricmc.loom.task.RemapJarTask>("remapJar").get().archiveFile.get().asFile) }) {
  exclude("fabric.mod.json", "net/mystrix/supernovaveil/client/**", "supernovaveil.client.mixins.json", "assets/**", "LICENSE-KENNEY-SFX.txt", "SFX-SOURCES.txt")
 }
 from(layout.buildDirectory.dir("distribution-metadata/server"))
}
tasks.named("assemble") { dependsOn(clientJar, serverJar) }

tasks.withType<Jar>().configureEach {
 duplicatesStrategy = DuplicatesStrategy.EXCLUDE
 exclude(*obsoleteQuasarResources)
 from("LICENSE-ORIGINAL.txt", "CREDITS.txt")
}
