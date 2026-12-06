package me.azraftaohid.snapnote

import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

class ArchitectureBoundaryTest {
    private val rootPackage = "me.azraftaohid.snapnote"

    private val nonUiCorePackages =
        setOf(
            "$rootPackage.core.model",
            "$rootPackage.core.common",
            "$rootPackage.core.database",
            "$rootPackage.core.datastore",
            "$rootPackage.core.storage",
            "$rootPackage.core.media",
            "$rootPackage.core.rendering",
            "$rootPackage.core.data",
        )

    private fun mainKotlinFiles(): List<File> {
        val srcRoot =
            listOf(File("src/main/java"), File("app/src/main/java"))
                .firstOrNull { it.isDirectory }
                ?: error("Could not locate src/main/java from ${File(".").absolutePath}")
        val files =
            srcRoot
                .walkTopDown()
                .filter { it.isFile && it.extension == "kt" }
                .sortedBy { it.path }
                .toList()
        assertTrue("Expected Kotlin source files under ${srcRoot.path}", files.isNotEmpty())
        return files
    }

    private fun File.declaredPackage(): String? =
        readLines()
            .firstOrNull { it.trimStart().startsWith("package ") }
            ?.trim()
            ?.removePrefix("package ")
            ?.trim()

    private fun File.importLines(): List<String> =
        readLines()
            .map { it.trim() }
            .filter { it.startsWith("import ") }
            .map { it.removePrefix("import ").trim() }

    @Test
    fun nonUiCorePackages_haveNoComposeImports() {
        val violations = mutableListOf<String>()
        mainKotlinFiles().forEach { file ->
            val pkg = file.declaredPackage() ?: return@forEach
            val isNonUiCore = nonUiCorePackages.any { pkg == it || pkg.startsWith("$it.") }
            if (!isNonUiCore) return@forEach

            file
                .importLines()
                .filter { it.startsWith("androidx.compose.") }
                .forEach { imp -> violations += "${file.path}: forbidden Compose import '$imp'" }
        }
        assertTrue(violations.joinToString("\n"), violations.isEmpty())
    }

    @Test
    fun coreModel_hasNoAndroidOrComposeImports_andNoDisplayStringProperties() {
        val violations = mutableListOf<String>()
        val modelPackage = "$rootPackage.core.model"
        val modelFiles =
            mainKotlinFiles().filter { file ->
                val pkg = file.declaredPackage() ?: return@filter false
                pkg == modelPackage || pkg.startsWith("$modelPackage.")
            }
        assertTrue("Expected at least one file in $modelPackage", modelFiles.isNotEmpty())

        val displayStringPattern = Regex("""\bval\s+(label|title|shortBadge|description|hudLabel)\s*:\s*String\b""")
        modelFiles.forEach { file ->
            file
                .importLines()
                .filter { it.startsWith("android.") || it.startsWith("androidx.") }
                .forEach { imp -> violations += "${file.path}: forbidden Android/AndroidX import '$imp'" }

            file.readLines().forEachIndexed { idx, line ->
                if (displayStringPattern.containsMatchIn(line)) {
                    violations += "${file.path}:${idx + 1}: display string property not allowed in core.model"
                }
            }
        }
        assertTrue(violations.joinToString("\n"), violations.isEmpty())
    }

    @Test
    fun featurePackages_doNotImportOtherFeatures() {
        val violations = mutableListOf<String>()
        val featurePrefix = "$rootPackage.feature."
        mainKotlinFiles().forEach { file ->
            val pkg = file.declaredPackage() ?: return@forEach
            if (!pkg.startsWith(featurePrefix)) return@forEach
            val ownFeature = pkg.removePrefix(featurePrefix).substringBefore('.')

            file
                .importLines()
                .filter { it.startsWith(featurePrefix) }
                .forEach { imp ->
                    val targetFeature = imp.removePrefix(featurePrefix).substringBefore('.')
                    if (targetFeature != ownFeature) {
                        violations += "${file.path}: cross-feature import '$imp' from feature.$ownFeature"
                    }
                }
        }
        assertTrue(violations.joinToString("\n"), violations.isEmpty())
    }

    @Test
    fun corePackages_respectIntraCoreDependencyArrows() {
        val corePrefix = "$rootPackage.core."
        val allowedIntraCoreDeps =
            mapOf(
                "model" to emptySet(),
                "common" to setOf("model"),
                "database" to setOf("model", "common"),
                "datastore" to setOf("model", "common"),
                "storage" to setOf("model", "common"),
                "media" to setOf("model", "common", "storage"),
                "rendering" to setOf("model", "common", "storage"),
                "data" to setOf("model", "common", "database", "datastore", "storage", "media", "rendering"),
                "designsystem" to setOf("model"),
            )
        val allowedDesignSystemRenderingImports =
            setOf(
                "$rootPackage.core.rendering.FontProvider",
            )
        val violations = mutableListOf<String>()

        mainKotlinFiles().forEach { file ->
            val pkg = file.declaredPackage() ?: return@forEach
            if (!pkg.startsWith(corePrefix)) return@forEach
            val ownLayer = pkg.removePrefix(corePrefix).substringBefore('.')
            val allowedTargets = allowedIntraCoreDeps[ownLayer]
            if (allowedTargets == null) {
                violations += "${file.path}: unclassified core layer '$ownLayer'"
                return@forEach
            }

            file.importLines().forEach { imp ->
                if (!imp.startsWith("$rootPackage.")) return@forEach
                if (imp == "$rootPackage.R" || imp == "$rootPackage.BuildConfig") {
                    if (ownLayer == "model") {
                        violations += "${file.path}: core.model must not import '$imp'"
                    }
                    return@forEach
                }
                if (imp.startsWith("$rootPackage.feature.") || imp.startsWith("$rootPackage.navigation.")) {
                    violations += "${file.path}: core.$ownLayer must not depend on '$imp'"
                    return@forEach
                }
                if (imp.startsWith(corePrefix)) {
                    val targetLayer = imp.removePrefix(corePrefix).substringBefore('.')
                    if (targetLayer == ownLayer) return@forEach
                    if (ownLayer == "designsystem" && imp in allowedDesignSystemRenderingImports) return@forEach
                    if (targetLayer !in allowedTargets) {
                        violations += "${file.path}: forbidden intra-core import '$imp' from core.$ownLayer"
                    }
                } else {
                    violations += "${file.path}: core.$ownLayer must not import app-level symbol '$imp'"
                }
            }
        }
        assertTrue(violations.joinToString("\n"), violations.isEmpty())
    }

    @Test
    fun mainSources_containNoForbiddenTokens() {
        val violations = mutableListOf<String>()
        val forbiddenTokens =
            listOf(
                "com.example",
                "GlobalScope",
                "snaps_index.json",
                "toBitmap()",
                "decodeResource(",
                "isFakeBoldText",
                "MyApplicationTheme",
                "SnapNoteRepository",
                "SnapNoteViewModel",
            )
        mainKotlinFiles().forEach { file ->
            file.readLines().forEachIndexed { idx, line ->
                forbiddenTokens.forEach { token ->
                    if (line.contains(token)) {
                        violations += "${file.path}:${idx + 1}: forbidden token '$token'"
                    }
                }
            }
        }
        assertTrue(violations.joinToString("\n"), violations.isEmpty())
    }

    @Test
    fun resources_containNoStockSampleImages() {
        val resRoot =
            listOf(File("src/main/res"), File("app/src/main/res"))
                .firstOrNull { it.isDirectory }
                ?: error("Could not locate src/main/res from ${File(".").absolutePath}")
        val sampleAssets =
            resRoot
                .walkTopDown()
                .filter { it.isFile && it.name.startsWith("img_sample_capture") }
                .map { it.path }
                .toList()
        assertTrue("Unexpected stock sample assets: $sampleAssets", sampleAssets.isEmpty())
    }

    @Test
    fun launcherIcons_monochromeIsVector_andNoPlaceholderColorsRemain() {
        val resRoot =
            listOf(File("src/main/res"), File("app/src/main/res"))
                .firstOrNull { it.isDirectory }
                ?: error("Could not locate src/main/res from ${File(".").absolutePath}")

        val monochromeFile = File(resRoot, "drawable/ic_launcher_monochrome.xml")
        assertTrue("Expected ${monochromeFile.path} to exist", monochromeFile.isFile)
        val monochromeXml = monochromeFile.readText()
        assertTrue("Monochrome icon must be a <vector> drawable", monochromeXml.contains("<vector"))
        assertTrue("Monochrome icon must not wrap a bitmap/layer-list", !monochromeXml.contains("<layer-list"))
        assertTrue("Monochrome icon must not reference raster images", !monochromeXml.contains("img_app_logo"))

        val foregroundFile = File(resRoot, "drawable/ic_launcher_foreground.xml")
        assertTrue("Expected ${foregroundFile.path} to exist", foregroundFile.isFile)
        val foregroundXml = foregroundFile.readText()
        assertTrue("Foreground icon must be a <vector> drawable", foregroundXml.contains("<vector"))
        assertTrue("Foreground icon must not wrap a bitmap/layer-list", !foregroundXml.contains("<layer-list"))
        assertTrue("Foreground icon must not reference raster images", !foregroundXml.contains("img_app_logo"))

        val legacyRasterLauncherIcons =
            resRoot
                .walkTopDown()
                .filter { file ->
                    file.isFile &&
                        (
                            (file.parentFile?.name?.startsWith("mipmap-") == true && file.extension == "png") ||
                                file.name.startsWith("img_app_logo")
                        )
                }.map { it.path }
                .toList()
        assertTrue("Unexpected legacy raster launcher assets: $legacyRasterLauncherIcons", legacyRasterLauncherIcons.isEmpty())

        listOf("mipmap-anydpi/ic_launcher.xml", "mipmap-anydpi/ic_launcher_round.xml").forEach { rel ->
            val adaptiveFile = File(resRoot, rel)
            assertTrue("Expected ${adaptiveFile.path} to exist", adaptiveFile.isFile)
            val content = adaptiveFile.readText()
            assertTrue(
                "$rel must point <monochrome> to @drawable/ic_launcher_monochrome",
                content.contains("""<monochrome android:drawable="@drawable/ic_launcher_monochrome" />"""),
            )
        }

        val colorsFile = File(resRoot, "values/colors.xml")
        if (colorsFile.isFile) {
            val colorsText = colorsFile.readText()
            assertTrue("Placeholder purple_* colors must be deleted", !colorsText.contains("purple_"))
            assertTrue("Placeholder teal_* colors must be deleted", !colorsText.contains("teal_"))
        }
    }
}
