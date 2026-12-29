// Managed by openhealth-dev-rules. No adjacent rules checkout required.
import org.gradle.api.artifacts.VersionCatalogsExtension

val versions = extensions.getByType<VersionCatalogsExtension>().named("libs")
group = "us.myong.openhealth"
version = versions.findVersion("openhealth").get().requiredVersion

tasks.withType<Test>().configureEach { useJUnitPlatform() }

val sources = file("src/main/kotlin")
val domain = project.name == "openhealth-domain"
val namespace = if (domain) "us.myong.openhealth.domain" else "us.myong.openhealth.infrastructure"

val checkOpenHealthArchitecture by tasks.registering {
    group = "verification"
    description = "Verify Kotlin package paths and OpenHealth library dependency boundaries."
    inputs.files(fileTree(sources) { include("**/*.kt") })
    inputs.property("namespace", namespace)
    doLast {
        val violations = mutableListOf<String>()
        inputs.files.forEach { file ->
            val path = file.relativeTo(sources).invariantSeparatorsPath
            val expected = path.substringBeforeLast('/', "").replace('/', '.')
            val lines = file.readLines().map { it.trim() }
            if ("package $expected" !in lines || !(expected == namespace || expected.startsWith("$namespace."))) {
                violations += "$path must declare its directory package under $namespace"
            }
            if (domain && expected.removePrefix("$namespace.") !in setOf("model", "port", "service", "error")) {
                violations += "$path is outside the shared domain layout"
            }
            lines.filter { it.startsWith("import ") }.forEach { line ->
                val target = line.removePrefix("import ").substringBefore(" as ")
                if (target.startsWith("us.myong.openhealth.api.") || target.startsWith("us.myong.openhealth.emr.")) {
                    violations += "$path depends on application code"
                }
                if (domain && listOf("kotlin.", "java.", "$namespace.").none { target.startsWith(it) }) {
                    violations += "$path imports a framework or adapter"
                }
                if (domain && expected == "$namespace.model" && target.startsWith("$namespace.") &&
                    !target.startsWith("$namespace.model.")) {
                    violations += "$path introduces an outward model dependency"
                }
            }
        }
        check(violations.isEmpty()) { violations.sorted().joinToString("\n") }
    }
}

tasks.named("check") { dependsOn(checkOpenHealthArchitecture) }
