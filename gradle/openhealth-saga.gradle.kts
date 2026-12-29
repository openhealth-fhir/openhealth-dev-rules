// Managed by openhealth-dev-rules.
val verifyArchitecture by tasks.registering {
    group = "verification"
    val sources = fileTree("src/main/kotlin") { include("**/*.kt") }
    inputs.files(sources)
    doLast {
        val root = "us.myong.openhealth.saga"
        sources.forEach { file ->
            val pkg = file.parentFile.relativeTo(project.file("src/main/kotlin")).invariantSeparatorsPath.replace('/', '.')
            val lines = file.readLines().map { it.trim() }
            check("package $pkg" in lines) { "Mismatched package in $file" }
            val imports = lines.filter { it.startsWith("import ") }.map { it.removePrefix("import ") }
            val layer = pkg.removePrefix(root).removePrefix(".")
            fun forbid(vararg names: String) = check(imports.none { imp -> names.any { imp.startsWith(it) } }) {
                "Invalid dependency in $file"
            }
            when (layer) {
                "" -> check(file.name == "SagaApplication.kt")
                "domain" -> check(imports.all { it.startsWith("java.") || it.startsWith("kotlin.") })
                "application.command", "application.query", "application.readmodel", "application.port" -> {
                    forbid("$root.infrastructure", "$root.presentation", "org.springframework.jdbc", "org.springframework.kafka")
                    if (layer != "application.command") forbid("$root.application.command")
                    if (layer == "application.query") {
                        forbid("$root.application.port.SagaJournal")
                        check(lines.any { it.contains("@Transactional(readOnly = true)") })
                    }
                    if (layer == "application.command") forbid("$root.application.query", "$root.application.port.SagaProjection")
                }
                "infrastructure.security" -> forbid("$root.application", "$root.presentation", "org.springframework.jdbc")
                "infrastructure.jdbc" -> forbid("$root.presentation", "$root.application.command", "org.springframework.kafka")
                "infrastructure.redis", "infrastructure.kafka" -> forbid("$root.presentation", "org.springframework.jdbc")
                "presentation" -> forbid("$root.infrastructure", "$root.application.port", "org.springframework.jdbc")
                else -> error("Unknown saga layer $layer")
            }
        }
    }
}
tasks.named("check") { dependsOn(verifyArchitecture) }
