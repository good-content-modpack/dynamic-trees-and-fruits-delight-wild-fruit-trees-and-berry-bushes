import java.nio.file.Files
import java.nio.file.LinkOption
import java.nio.file.StandardCopyOption
import java.nio.file.StandardOpenOption
import java.util.Properties
import java.util.UUID

plugins {
    java
    id("net.minecraftforge.gradle") version "6.0.54"
    id("org.spongepowered.mixin") version "0.7.38"
}
// Explicit user retirement: no legacy/v2/optional adult-size calibration or its diagnostics.
// Reject old entry points BEFORE allocating an attempt, rather than silently skipping a profile.
val retiredGrowthProperties = setOf("optionalGrowthCalibration", "optionalGrowthCalibrationForms",
    "growthFixtureVersion", "growthFixtureScope", "growthFixtureControl", "growthDiagnostics",
    "originalEventTrace", "originalEventTraceScope", "lightQueueProof")
val retiredPropertyNames = retiredGrowthProperties + retiredGrowthProperties.map { "wild_fruit_trees.$it" } +
    setOf("wild_fruit_trees.calibration.forms")
fun hasRetiredJvmFlag(args: Iterable<String>): Boolean = args.any { argument ->
    argument.startsWith("-D") && argument.substring(2).substringBefore('=').trim() in retiredPropertyNames
}
require(retiredPropertyNames.none { name -> project.hasProperty(name) || System.getProperty(name) != null }) {
    "RETIRED: adult-size/manual-growth-pulse calibration and associated diagnostics"
}
group = "com.goodcontent"
version = property("mod_version") as String
base { archivesName.set("dynamic-trees-and-fruits-delight-wild-fruit-trees-and-berry-bushes") }
java { toolchain.languageVersion.set(JavaLanguageVersion.of(17)) }
val nativeAttempts = project.file("run-gametest/attempts").toPath()
val requestedAttempt = providers.gradleProperty("nativeGameTestAttemptId").orNull
val nativeAttemptId = requestedAttempt?.let {
    UUID.fromString(it).toString().also { canonical -> require(canonical == it) { "Noncanonical native attempt UUID" } }
} ?: UUID.randomUUID().toString()
val nativeAttempt = nativeAttempts.resolve(nativeAttemptId).toFile()
minecraft {
    mappings("official", "1.20.1")
    copyIdeResources = true
    runs {
        configureEach {
            workingDirectory(project.file("run"))
            property("forge.logging.console.level", "info")
            property("mixin.env.remapRefMap", "true")
            property("mixin.env.refMapRemappingFile", "${projectDir}/build/createSrgToMcp/output.srg")
            mods { create("wild_fruit_trees") { source(sourceSets.main.get()) } }
        }
        create("client")
        create("server") { arg("--nogui") }
        create("gameTestServer") {
            workingDirectory(nativeAttempt)
            property("forge.enabledGameTestNamespaces", "wild_fruit_trees")
            property("wild_fruit_trees.fixture.registerTools", "true")
            property("wild_fruit_trees.fixture.tconstruct", (!project.hasProperty("withoutTConFixture")).toString())
            property("wild_fruit_trees.fixture.ars_nouveau", (!project.hasProperty("withoutArsFixture")).toString())
            property("wild_fruit_trees.fixture.wild_addons", (!project.hasProperty("withoutWildAddonsFixture")).toString())
            arg("--nogui")
        }
    }
}
repositories {
    maven("https://maven.minecraftforge.net")
    maven("https://cursemaven.com") { content { includeGroup("curse.maven") } }
    mavenCentral()
}
val coconutNativeAbi by configurations.creating { isTransitive = false }
dependencies {
    add(coconutNativeAbi.name, "curse.maven:natures-spirit-1044992:6962783")
    minecraft("net.minecraftforge:forge:1.20.1-47.4.13")
    implementation(fg.deobf("curse.maven:dynamic-trees-252818:8227003"))
    implementation(fg.deobf("curse.maven:dynamic-trees-fruits-delight-1360918:7079680"))
    runtimeOnly(fg.deobf("curse.maven:fruits-delight-943774:9787900"))
    runtimeOnly(fg.deobf("curse.maven:farmers-delight-398521:8765179"))
    runtimeOnly(fg.deobf("curse.maven:patchouli-306770:7731017"))
    compileOnly(fg.deobf("curse.maven:tconstruct-74072:8944121"))
    compileOnly(fg.deobf("curse.maven:mantle-74924:9446748"))
    if (!project.hasProperty("withoutTConFixture")) {
        runtimeOnly(fg.deobf("curse.maven:tconstruct-74072:8944121"))
        runtimeOnly(fg.deobf("curse.maven:mantle-74924:9446748"))
    }
    if (!project.hasProperty("withoutArsFixture")) {
        runtimeOnly(fg.deobf("curse.maven:ars-nouveau-401955:6688854"))
        runtimeOnly(fg.deobf("curse.maven:curios-309927:6418456"))
        runtimeOnly(fg.deobf("curse.maven:geckolib-388172:7553267"))
    }
    compileOnly(fg.deobf("curse.maven:natures-spirit-1044992:6962783"))
    compileOnly(fg.deobf("curse.maven:dynamic-trees-plus-478155:7502535"))
    compileOnly(fg.deobf("curse.maven:dynamic-trees-natures-spirit-1049917:6735910"))
    if (!project.hasProperty("withoutWildAddonsFixture")) {
        runtimeOnly(fg.deobf("curse.maven:dynamic-trees-plus-478155:7502535"))
        runtimeOnly(fg.deobf("curse.maven:dynamic-trees-natures-spirit-1049917:6735910"))
        runtimeOnly(fg.deobf("curse.maven:natures-spirit-1044992:6962783"))
        runtimeOnly(fg.deobf("curse.maven:terrablender-563928:6290448"))
        runtimeOnly(fg.deobf("curse.maven:dynamic-trees-quark-386753:5511673"))
        runtimeOnly(fg.deobf("curse.maven:quark-243121:6427817"))
        runtimeOnly(fg.deobf("curse.maven:zeta-968868:7335229"))
    }
    annotationProcessor("org.spongepowered:mixin:0.8.5:processor")
    testImplementation("org.junit.jupiter:junit-jupiter:5.10.2")
}
mixin {
    add(sourceSets.main.get(), "wild_fruit_trees.refmap.json")
    config("wild_fruit_trees.mixins.json")
}
tasks.withType<JavaCompile>().configureEach {
    options.release.set(17)
    options.isIncremental = false
}
tasks.named<JavaCompile>("compileJava") { outputs.file(layout.buildDirectory.file("tmp/compileJava/compileJava-refmap.json")) }
val prepareMixinResources by tasks.registering(Copy::class) {
    dependsOn("compileJava")
    from(layout.buildDirectory.file("tmp/compileJava/compileJava-refmap.json"))
    into(layout.buildDirectory.dir("generated/mixinResources"))
    rename { "wild_fruit_trees.refmap.json" }
}
val fruitTrees by tasks.registering(Exec::class) {
    val generator = file("src/main/treegen/landmarks.py")
    val output = layout.buildDirectory.dir("generated/fruitTrees")
    inputs.file(generator)
    outputs.dir(output)
    commandLine("python3", "-B", generator, output.get().asFile)
}
sourceSets.main {
    resources.srcDir(prepareMixinResources)
    resources.srcDir(fruitTrees)
}
tasks.test { useJUnitPlatform() }
tasks.named<Jar>("jar") {
    destinationDirectory.set(layout.buildDirectory.dir("intermediates/jar"))
    exclude("com/goodcontent/wildfruittrees/gametest/**", "gameteststructures/**", "**/*native-light*", "**/*original-events*", "**/*.wftord", "**/*light-queue-proof*", "**/*.wftq", "**/*growth-v2*")
    filesMatching("wild_fruit_trees.refmap.json") { duplicatesStrategy = DuplicatesStrategy.EXCLUDE }
    manifest { attributes("Implementation-Version" to project.version) }
    finalizedBy("reobfJar")
}
val reobfuscatedRuntime = layout.buildDirectory.file("reobfJar/output.jar")
tasks.matching { it.name == "reobfJar" }.configureEach {
    outputs.file(reobfuscatedRuntime)
    outputs.upToDateWhen { false } // Forge's remapper also rewrites its working input JAR.
    doFirst { Files.deleteIfExists(reobfuscatedRuntime.get().asFile.toPath()) }
}
val stagedRuntime = layout.buildDirectory.file(base.archivesName.map { "libs/$it-${project.version}.jar" })
val stageRuntimeJar by tasks.registering {
    dependsOn("reobfJar")
    inputs.file(reobfuscatedRuntime)
    outputs.file(stagedRuntime)
    doLast {
        val source = reobfuscatedRuntime.get().asFile.toPath()
        check(Files.isRegularFile(source,LinkOption.NOFOLLOW_LINKS) && Files.size(source) > 0) {
            "Required Forge reobfuscation output missing: $source"
        }
        val artifact = stagedRuntime.get().asFile.toPath()
        Files.createDirectories(artifact.parent)
        val temporary = Files.createTempFile(artifact.parent,".wild-fruit-runtime-",".part")
        try {
            Files.copy(source,temporary,StandardCopyOption.REPLACE_EXISTING)
            Files.move(temporary,artifact,StandardCopyOption.REPLACE_EXISTING,StandardCopyOption.ATOMIC_MOVE)
        } finally { Files.deleteIfExists(temporary) }
    }
}
tasks.named("assemble") { dependsOn(stageRuntimeJar) }
val syncGameTestStructures by tasks.registering(Copy::class) {
    from("src/main/resources/gameteststructures")
    into(nativeAttempt.resolve("gameteststructures"))
}
val prepareGameTestFiles by tasks.registering(Copy::class) {
    from("src/gametest/fixture") { include("defaultconfigs/dynamictrees-server.toml", "server.properties") }
    // Optional pack-owned flat tree rules, never bundled in the mod.
    providers.gradleProperty("overworldFruitRules").orNull?.let { path ->
        val rules = project.file(path)
        require(rules.isFile && rules.name == "overworld.json") { "Missing Overworld fruit rules: $rules" }
        from(rules) { into("trees/minecraft/world_gen") }
    }
    into(nativeAttempt)
    // The same task owns both creation and canonical seed serialization.
    doLast {
        val path = nativeAttempt.resolve("server.properties").toPath()
        check(Files.isRegularFile(path, LinkOption.NOFOLLOW_LINKS)) { "Missing owned GameTest server.properties" }
        val properties = Properties()
        Files.newInputStream(path).use(properties::load)
        properties.setProperty("level-seed", "8675309")
        val staged = Files.createTempFile(path.parent, ".server-properties-", ".part")
        try {
            Files.newOutputStream(staged).use { properties.store(it, "Owned GameTest server settings") }
            Files.move(staged, path, StandardCopyOption.ATOMIC_MOVE, StandardCopyOption.REPLACE_EXISTING)
        } finally { Files.deleteIfExists(staged) }
    }
}
val resetGameTestWorld by tasks.registering {
    doLast { check(!nativeAttempt.resolve("world").exists()) { "Refusing existing native world; retain the entire prior attempt" } }
}
val verifyNativeRunConfigGuard by tasks.registering {
    doLast {
        require(generateSequence(nativeAttempts) { it.parent }.none { Files.isSymbolicLink(it) }) {
            "Native attempt ancestry must not be a symlink"
        }
        Files.createDirectories(nativeAttempts)
        Files.createDirectory(nativeAttempts.resolve(nativeAttemptId))
        logger.lifecycle("Native GameTest fresh UUID admitted: $nativeAttemptId; existing world=false")
        minecraft.runs.forEach { run ->
            val native = run.name == "gameTestServer"
            val expectedSources = mutableSetOf(sourceSets.main.get())
            val nativeTimingEnabled = native && System.getenv("BC_TIMING_NATIVE") == "true"
            if (nativeTimingEnabled) {
                check(project.extensions.extraProperties.has("bcNativeTimingInstalled") &&
                    project.extensions.extraProperties.get("bcNativeTimingInstalled") == true) { "Native timing requires owning Root adapter" }
                val timing = sourceSets.getByName("bcNativeTiming")
                check(timing.java.srcDirs.size == 1 && timing.resources.srcDirs.size == 1 &&
                    timing.java.srcDirs.single().resolve("bc/nonshipping/nativetiming/NativeTimingObserver.java").isFile &&
                    timing.resources.srcDirs.single().resolve("bc_native_timing.mixins.json").isFile &&
                    timing.output.classesDirs.files.intersect(sourceSets.main.get().output.classesDirs.files).isEmpty()) { "Native timing source isolation drift" }
                expectedSources.add(timing)
            }
            check(run.allSources.toSet() == expectedSources && run.mods.getByName("wild_fruit_trees").sources.toSet() == expectedSources) { "Native/ordinary classpath drift" }
            check((run.properties["wild_fruit_trees.fixture.registerTools"] == "true") == native) { "Test tools escaped their native RunConfig" }
            check(run.properties.keys.none { it in retiredPropertyNames } && !hasRetiredJvmFlag(run.jvmArgs.map { it.toString() })) {
                "Retired calibration property injected"
            }
            if (native) {
                check(file(run.workingDirectory).canonicalFile == nativeAttempt.canonicalFile) { "Native directory drift" }
                check(run.properties["forge.enabledGameTestNamespaces"] == "wild_fruit_trees") { "Native namespace drift" }
                val pinnedSdkArgs = listOf("--launchTarget", "forgegametestserveruserdev", "--gameDir", ".",
                    "--fml.forgeVersion", "47.4.13", "--fml.mcVersion", "1.20.1", "--fml.forgeGroup",
                    "net.minecraftforge", "--fml.mcpVersion", "20230612.114412")
                val expectedArgs = pinnedSdkArgs + listOf("--nogui") +
                    (if (nativeTimingEnabled) listOf("--mixin.config", "bc_native_timing.mixins.json") else emptyList()) +
                    listOf("--mixin.config", "wild_fruit_trees.mixins.json")
                check(run.args.map { it.toString() } == expectedArgs) { "Native effective SDK/authored args override: ${run.args}" }
                check(!nativeAttempt.resolve("world").exists() && !nativeAttempt.resolve("server.properties").exists()) { "Native input existed before own prepare" }
                val receipt = Properties()
                receipt.setProperty("phase", "BEFORE_OWN_PREPARE_OR_ENGINE")
                receipt.setProperty("attempt", nativeAttemptId)
                receipt.setProperty("actualRunConfigDirectory", file(run.workingDirectory).canonicalPath)
                receipt.setProperty("actualNamespace", "wild_fruit_trees")
                receipt.setProperty("actualArgs", run.args.joinToString(" "))
                receipt.setProperty("profile", "functional25-calibration-retired-v1")
                receipt.setProperty("worldAbsent", "true")
                receipt.setProperty("propertiesAbsent", "true")
                receipt.setProperty("customProviderBindingConsumed", "false")
                listOf("tconstruct", "ars_nouveau", "wild_addons").forEach { name ->
                    receipt.setProperty("actualFixture.$name", run.properties["wild_fruit_trees.fixture.$name"].toString())
                }
                Files.newBufferedWriter(nativeAttempt.resolve("before-own-prepare.properties").toPath(), StandardOpenOption.CREATE_NEW).use {
                    receipt.store(it, "Actual functional native RunConfig; calibration retired, not an acceptance verdict")
                }
            } else check(file(run.workingDirectory).canonicalFile == file("run").canonicalFile) { "Ordinary directory drift" }
        }
    }
}
listOf(syncGameTestStructures, prepareGameTestFiles, resetGameTestWorld).forEach {
    it.configure { dependsOn(verifyNativeRunConfigGuard) }
}
tasks.matching { it.name.startsWith("prepareRunGameTestServer") }.configureEach {
    dependsOn(syncGameTestStructures, prepareGameTestFiles, resetGameTestWorld)
}
tasks.withType<JavaExec>().matching { it.name == "runGameTestServer" }.configureEach {
    doFirst {
        check(!hasRetiredJvmFlag(allJvmArgs) && systemProperties.keys.none { it in retiredPropertyNames }) {
            "RETIRED: native launch carries a retired calibration property"
        }
    }
}
val verifyScripts by tasks.registering(Exec::class) {
    commandLine("python3", "-B", "-m", "unittest", "discover", "-s", "scripts", "-p", "test_*.py")
}
val verifyNativeLog by tasks.registering(Exec::class) {
    dependsOn("runGameTestServer")
    commandLine("python3", "-B", "scripts/verify_artifact.py", "log", nativeAttempt.resolve("logs/latest.log").absolutePath)
}
val verifyCoconutMapping by tasks.registering {
    doLast {
        val mapped = configurations.compileClasspath.get().files.single { it.name.startsWith("natures-spirit-1044992-6962783_mapped_") && it.extension == "jar" }
        val processor = configurations.annotationProcessor.get().files.single { it.name == "mixin-0.8.5-processor.jar" }
        exec { commandLine("python3", "-B", "scripts/coconut_mapping.py", "native", coconutNativeAbi.singleFile.absolutePath, mapped.absolutePath) }
        exec { commandLine("python3", "-B", "scripts/check_coconut_ap.py", processor.absolutePath) }
    }
}
val verifyRuntimeJar by tasks.registering(Exec::class) {
    dependsOn(stageRuntimeJar, verifyCoconutMapping)
    commandLine("python3", "-B", "scripts/verify_artifact.py", "jar", "build/libs/${base.archivesName.get()}-$version.jar")
}
tasks.register("verifyFast") { dependsOn("check", verifyScripts, verifyNativeRunConfigGuard) }
tasks.register("verifyFull") { dependsOn("verifyFast", verifyNativeLog, verifyRuntimeJar) }
