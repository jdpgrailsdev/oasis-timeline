import com.github.gradle.node.npm.task.NpmTask
import java.time.LocalDate
import java.time.format.DateTimeFormatter

val formatter: DateTimeFormatter = DateTimeFormatter.ofPattern("EEEE, MMMM dd, yyyy")
val updatedAt: String = LocalDate.now().format(formatter)

plugins {
    alias(libs.plugins.spotless)
    alias(libs.plugins.node.gradle)
    alias(libs.plugins.git.publish)
}

gitPublish {
    repoUri.set("git@github.com:jdpgrailsdev/oasis-timeline.git")
    branch.set("gh-pages")

    contents {
        from(projectDir) {
            include("CNAME")
        }
        from(project.layout.buildDirectory.dir(".")) {
            include("**.js")
            include("**.json")
            include("**.html")
            exclude("dist/*.tar")
            exclude("__test__/**")
        }
        from(project.layout.buildDirectory.dir("favicons")) {
            into("favicons")
        }
        from(project.layout.buildDirectory.dir("fonts")) {
            into("fonts")
        }
        from(project.layout.buildDirectory.dir("images")) {
            into("images")
        }
        from(project.layout.buildDirectory.dir("sources")) {
            into("sources")
        }
        from(project.layout.buildDirectory.dir("static")) {
            into("static")
        }
        from(project.layout.buildDirectory.dir("stylesheets")) {
            into("stylesheets")
        }
    }

    commitMessage.set("Updating site.")
}

node {
    version.set(libs.versions.node.get())
    npmVersion.set(libs.versions.npm.get())
    download.set(true)
}

spotless {
    format("styling") {
        target("public/stylesheets/**/*.css")
        prettier().config(mapOf("parser" to "css", "printWidth" to 150, "singleQuote" to true, "tabWidth" to 4))
//        licenseHeaderFile("${project.rootProject.projectDir}/LICENSE_HEADER", "")
    }
    typescript {
        target("src/**/*.tsx")
//        tsfmt().config(mapOf("indentSize" to 4, "convertTabsToSpaces" to true))
//        licenseHeaderFile("${project.rootProject.projectDir}/LICENSE_HEADER", "(import|const|declare|export|var) ")
    }
}

tasks.register<NpmTask>("install") {
    description = "Installs npm dependencies from package-lock.json"
    npmCommand.set(listOf("ci", "--legacy-peer-deps"))
}

tasks.register<NpmTask>("start") {
    description = "Starts the web application"
    npmCommand.set(listOf("run-script"))
    args.set(listOf("start"))
    environment.set(mapOf("REACT_APP_UPDATED_AT" to updatedAt))
}

tasks.register<NpmTask>("buildPackage") {
    description = "Builds the npm package"
    npmCommand.set(listOf("run-script"))
    args.set(listOf("build"))
    environment.set(mapOf("REACT_APP_UPDATED_AT" to updatedAt))
}

tasks.register<DefaultTask>("editReactRouterHashLink") {
    description = "Edits the reac-router-hash-link to work with the latest react-router package"
    dependsOn("install")
    // Hack to edit react-router-hash-link to work with latest react-router
    val projectDir = project.layout.projectDirectory
    doLast {
        val file = file("$projectDir/node_modules/react-router-hash-link/dist/react-router-hash-link.cjs.development.js")
        if (file.exists()) {
            val contents = file.readText(Charsets.UTF_8)
            file.writeText(contents.replace("var reactRouterDom = require('react-router-dom');", "var reactRouterDom = require('react-router');"))
        }
    }
}

tasks.register<NpmTask>("npmTest") {
    description = "Runs the npm tests"
    dependsOn("editReactRouterHashLink")
    npmCommand.set(listOf("run-script"))
    args.set(listOf("test", "--", "--watchAll=false"))
}

tasks.register<Delete>("delete") {
    description = "Deletes the build directory"
    delete(project.layout.buildDirectory)
}

tasks.register<Tar>("archive") {
    description = "Builds the web application archive"
    archiveBaseName.set(project.name)
    destinationDirectory.set(File("${project.layout.buildDirectory}/dist"))
    from ("$project.layout.buildDirectory") {
        exclude("dist/*.tar")
        exclude("__test__/**")
    }
}

tasks.register("fixSpotless") {
    description = "Ensures spotless directories exist before running"
    val buildDir = project.layout.buildDirectory
    doLast {
        listOf("spotless-node-modules-prettier-format",
            "spotless-node-modules-tsfmt-format").forEach {
            val tmpDir = File(buildDir.toString(), it)
            if (!tmpDir.exists()) {
                tmpDir.mkdirs()
            }
        }
    }
}

tasks.named("archive") {
    dependsOn(":${project.name}:build")
}
tasks.named("build") {
    dependsOn(listOf(":${project.name}:npmTest", ":${project.name}:buildPackage"))
    finalizedBy(":${project.name}:archive")
}
tasks.named("buildPackage") {
    dependsOn(listOf(":${project.name}:clean", ":${project.name}:install"))
}
tasks.named("check") {
    dependsOn(":${project.name}:npmTest")
}
tasks.named("clean") {
    dependsOn(":${project.name}:delete")
}
tasks.named("gitPublishCopy") {
    dependsOn(":${project.name}:archive")
    outputs.upToDateWhen { false }
}
tasks.named("gitPublishPush") {
    dependsOn(":${project.name}:archive")
    outputs.upToDateWhen { false }
}
tasks.named("publish") {
    dependsOn(listOf(":${project.name}:archive", ":${project.name}:gitPublishPush"))
}
tasks.named("spotlessCheck") {
    dependsOn(":${project.name}:fixSpotless")
}
tasks.named("npmTest") {
    dependsOn(listOf(":${project.name}:clean", ":${project.name}:install"))
}