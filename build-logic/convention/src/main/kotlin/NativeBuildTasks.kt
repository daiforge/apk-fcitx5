/*
 * SPDX-License-Identifier: LGPL-2.1-or-later
 * SPDX-FileCopyrightText: Copyright 2024-2025 Fcitx5 for Android Contributors
 */
import com.android.build.gradle.internal.cxx.model.CxxAbiModel
import com.android.build.gradle.tasks.ExternalNativeBuildJsonTask
import com.android.build.gradle.tasks.ExternalNativeBuildTask
import org.gradle.api.Action
import org.gradle.api.DefaultTask
import org.gradle.api.Project
import org.gradle.api.Task
import org.gradle.api.provider.Property
import org.gradle.api.provider.MapProperty
import org.gradle.api.file.DirectoryProperty
import org.gradle.api.file.RegularFileProperty
import org.gradle.api.tasks.Input
import org.gradle.api.tasks.InputFile
import org.gradle.api.tasks.OutputDirectory
import org.gradle.api.tasks.PathSensitive
import org.gradle.api.tasks.PathSensitivity
import org.gradle.api.tasks.Optional
import org.gradle.api.tasks.TaskAction
import org.gradle.kotlin.dsl.withType
import org.gradle.process.ExecOperations
import org.gradle.process.ExecSpec
import javax.inject.Inject
import java.io.File

fun ExternalNativeBuildJsonTask.abiModel(): CxxAbiModel {
    val abi = ExternalNativeBuildJsonTask::class.java.declaredFields.find { it.name == "abi" }!!
    abi.isAccessible = true
    return abi.get(this) as CxxAbiModel
}

/**
 * Extract only immutable path strings while configuring the project.
 * The AGP model is never stored in a Gradle task property or provider.
 */
data class CxxAbiInfo(
    val cmakeExecutable: String,
    val cxxBuildFolder: String
)

fun Project.getCxxAbiInfo(): CxxAbiInfo {
    val jsonTasks = tasks.withType<ExternalNativeBuildJsonTask>().toList()
    val requestedVariant = gradle.startParameter.taskNames
        .firstNotNullOfOrNull { taskName ->
            Regex("assemble([A-Z][A-Za-z0-9]*)$").find(taskName)?.groupValues?.get(1)
        }
    val jsonTask = requestedVariant?.let { variant ->
        jsonTasks.firstOrNull { it.name.endsWith(variant) }
    } ?: jsonTasks.firstOrNull { it.name.endsWith("Debug") }
        ?: jsonTasks.sortedBy { it.name }.lastOrNull()
        ?: error("No ExternalNativeBuildJsonTask found for $path")
    val model = jsonTask.abiModel()
    // AGP exposes a configuration-time placeholder here on Termux.
    // Resolve cmake through the process PATH when the install task executes.
    val cxxRoot = generateSequence(model.cxxBuildFolder) { it.parentFile }
        .firstOrNull { it.name == ".cxx" }
        ?: error("Cannot locate .cxx directory for $path")
    return CxxAbiInfo(
        cmakeExecutable = "cmake",
        cxxBuildFolder = cxxRoot.absolutePath
    )
}

abstract class CMakeBuildInstallTask : DefaultTask() {
    @get:Inject
    abstract val execOperations: ExecOperations

    @get:Input
    abstract val cmakeExecutable: Property<String>

    @get:Input
    abstract val cxxBuildFolder: Property<String>

    @get:Input
    @get:Optional
    abstract val buildTarget: Property<String>

    @get:Input
    @get:Optional
    abstract val installComponent: Property<String>

    @get:Input
    abstract val destDir: Property<File>

    @get:Input
    abstract val modifyFileSearch: MapProperty<String, String>

    @get:Input
    abstract val modifyFileReplace: MapProperty<String, String>

    init {
        modifyFileSearch.convention(emptyMap())
        modifyFileReplace.convention(emptyMap())
    }

    private fun exec(action: Action<ExecSpec>) {
        execOperations.exec(action).assertNormalExitValue()
    }

    private fun resolveBuildFolder(root: File): File {
        val candidates = root.walkTopDown()
            .filter { cache ->
                cache.isFile &&
                    cache.name == "CMakeCache.txt" &&
                    File(cache.parentFile, "cmake_install.cmake").isFile
            }
            .filter { cache ->
                val entries = cache.readLines()
                entries.contains("CMAKE_BUILD_TYPE:STRING=Debug") &&
                    cache.parentFile.invariantSeparatorsPath.endsWith("/arm64-v8a")
            }
            .map { it.parentFile }
            .toList()
        return candidates.firstOrNull()
            ?: error("No completed Debug/arm64-v8a CMake build found under $root")
    }

    @TaskAction
    fun execute() {
        val cmake = cmakeExecutable.get()
        val buildFolder = resolveBuildFolder(File(cxxBuildFolder.get())).absolutePath
        val buildTarget = this.buildTarget.getOrElse("")
        val installComponent = this.installComponent.getOrElse("")
        val destDir = this.destDir.get()
        if (buildTarget.isNotEmpty()) {
            exec {
                commandLine(cmake, "--build", buildFolder, "--target", buildTarget)
            }
        }
        if (installComponent.isNotEmpty()) {
            exec {
                environment("DESTDIR", destDir.absolutePath)
                commandLine(cmake, "--install", buildFolder, "--component", installComponent)
            }
        }
        val replacements = modifyFileSearch.get()
        val replacementValues = modifyFileReplace.get()
        replacements.forEach { (relativePath, searchText) ->
            val file = File(destDir, relativePath)
            if (file.isFile) {
                val replaceText = replacementValues[relativePath]
                    ?: error("Missing replacement text for $relativePath")
                file.writeText(file.readText().replace(searchText, replaceText))
            }
        }
    }
}

/**
 * Important: make sure that the task runs after than the native task.
 * Since we can't declare the dependency relationship, a weaker running order constraint must be enforced.
 */
fun Task.runAfterNativeBuild(project: Project) {
    project.tasks.withType<ExternalNativeBuildTask>().all externalNativeBuild@{
        this@runAfterNativeBuild.mustRunAfter(this@externalNativeBuild)
    }
}


/**
 * Generate compact ClearURLs rules as a normal cacheable asset-producing task.
 * Keeping the file transformation out of MergeSourceSetFolders.doLast avoids
 * retaining the Kotlin build-script instance in the Android merge task.
 */
abstract class ClearUrlsRulesTask : DefaultTask() {
    @get:InputFile
    @get:PathSensitive(PathSensitivity.RELATIVE)
    abstract val inputFile: RegularFileProperty

    @get:OutputDirectory
    abstract val outputDirectory: DirectoryProperty

    @TaskAction
    fun generate() {
        val parsed = groovy.json.JsonSlurper().parse(inputFile.get().asFile)
        val output = outputDirectory.get().asFile.resolve("data.min.json")
        output.parentFile.mkdirs()
        output.writeText(groovy.json.JsonOutput.toJson(parsed))
    }
}
