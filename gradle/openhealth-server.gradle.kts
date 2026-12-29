// Managed by openhealth-dev-rules.
val boundaries = mapOf(
    "openhealth-core" to emptySet(),
    "openhealth-contracts" to emptySet(),
    "openhealth-infrastructure" to emptySet(),
    "openhealth-api-ai" to setOf("openhealth-core"),
    "openhealth-adapter-ai" to emptySet(),
    "openhealth-infrastructure-cache" to setOf("openhealth-core"),
    "openhealth-spring-security" to setOf("openhealth-core"),
    "openhealth-infrastructure-jpa" to setOf("openhealth-infrastructure"),
    "openhealth-infrastructure-s3" to setOf("openhealth-infrastructure"),
    "openhealth-core-infrastructure-jdbc" to setOf("openhealth-infrastructure", "openhealth-core", "openhealth-contracts"),
    "openhealth-api-dicom" to setOf("openhealth-core"),
    "openhealth-api-fhir" to setOf("openhealth-core"),
    "openhealth-api-measurements" to setOf("openhealth-core"),
    "openhealth-infrastructure-events" to setOf("openhealth-infrastructure", "openhealth-contracts"),
    "openhealth-infrastructure-kafka" to setOf("openhealth-infrastructure-events"),
    "openhealth-infrastructure-redis" to setOf("openhealth-infrastructure-events"),
    "openhealth-infrastructure-pgmq" to setOf("openhealth-infrastructure-events"),
    "openhealth-infrastructure-mongodb" to setOf("openhealth-infrastructure-events", "openhealth-infrastructure"),
    "openhealth-api-kernel" to setOf("openhealth-core", "openhealth-contracts"),
    "openhealth-api-records" to setOf("openhealth-core", "openhealth-contracts", "openhealth-api-kernel"),
    "openhealth-api-imaging" to setOf("openhealth-core", "openhealth-contracts", "openhealth-api-kernel"),
    "openhealth-api-care" to setOf("openhealth-core", "openhealth-contracts", "openhealth-api-kernel"),
    "openhealth-api-personal" to setOf("openhealth-core", "openhealth-contracts", "openhealth-api-kernel"),
    "openhealth-api" to setOf("openhealth-api-kernel", "openhealth-api-records", "openhealth-api-imaging", "openhealth-api-care", "openhealth-api-personal",
        "openhealth-infrastructure-events", "openhealth-infrastructure-kafka", "openhealth-infrastructure-pgmq", "openhealth-infrastructure-redis", "openhealth-infrastructure-mongodb",
        "openhealth-api-ai", "openhealth-adapter-ai", "openhealth-infrastructure-cache",
        "openhealth-infrastructure", "openhealth-infrastructure-jpa",
        "openhealth-infrastructure-s3", "openhealth-spring-security", "openhealth-api-dicom", "openhealth-api-fhir", "openhealth-api-measurements", "openhealth-core", "openhealth-contracts", "openhealth-core-infrastructure-jdbc"),
)

val verifyArchitecture by tasks.registering {
    group = "verification"
    val modules = subprojects.map { it.name }.toSet()
    val files = fileTree(rootDir) { include("openhealth-*/src/main/kotlin/**/*.kt") }
    inputs.files(files)
    inputs.property("modules", modules)
    doLast {
        check(modules == boundaries.keys) { "Update the server module dependency policy" }
        files.forEach { file ->
            val module = file.relativeTo(rootDir).invariantSeparatorsPath.substringBefore('/')
            val pkg = file.parentFile.invariantSeparatorsPath.substringAfterLast("/src/main/kotlin/").replace('/', '.')
            val lines = file.readLines().map { it.trim() }
            check("package $pkg" in lines) { "Package does not match ${file.name}" }
            val imports = lines.filter { it.startsWith("import ") }.map { it.removePrefix("import ") }
            if (module != "openhealth-spring-security") {
                check(imports.none { it.startsWith("org.springframework.security.") })
            }
            when (module) {
                "openhealth-core" -> {
                    check(pkg.startsWith("us.myong.openhealth.core.") &&
                        (pkg.endsWith(".domain") || pkg.endsWith(".infrastructure.repository")))
                    check(imports.all { name -> listOf("kotlin.", "java.", "us.myong.openhealth.core.",
                        "us.myong.openhealth.domain.").any { name.startsWith(it) } }) { "Outward dependency in ${file.name}" }
                }
                "openhealth-api-kernel", "openhealth-api-records", "openhealth-api-imaging", "openhealth-api-care", "openhealth-api-personal",
                "openhealth-api", "openhealth-api-ai", "openhealth-api-dicom", "openhealth-api-fhir", "openhealth-api-measurements" -> {
                    if (module != "openhealth-api") {
                        check(pkg.startsWith("us.myong.openhealth.api." + module.removePrefix("openhealth-api-") + "."))
                    }
                    check(pkg.startsWith("us.myong.openhealth.api"))
                    if (pkg.endsWith(".query")) check(imports.none { ".command." in it } &&
                        lines.none { ".append(" in it || ".change(" in it }) { "Write in ${file.name}" }
                }
                "openhealth-core-infrastructure-jdbc" -> check(pkg.endsWith(".infrastructure.jdbc"))
                "openhealth-infrastructure-cache" -> check(pkg == "us.myong.openhealth.infrastructure.cache")
                "openhealth-adapter-ai" -> check(pkg == "us.myong.openhealth.infrastructure.ai")
                "openhealth-infrastructure" -> check(pkg == "us.myong.openhealth.infrastructure.storage")
                "openhealth-infrastructure-jpa" -> check(pkg == "us.myong.openhealth.infrastructure.jpa")
                "openhealth-infrastructure-s3" -> check(pkg == "us.myong.openhealth.infrastructure.storage.s3")
                "openhealth-spring-security" -> check(pkg == "us.myong.openhealth.infrastructure.security")
                "openhealth-infrastructure-events" -> check(pkg == "us.myong.openhealth.infrastructure.events")
                "openhealth-infrastructure-kafka" -> check(pkg == "us.myong.openhealth.infrastructure.kafka")
                "openhealth-infrastructure-redis" -> check(pkg == "us.myong.openhealth.infrastructure.redis")
                "openhealth-infrastructure-pgmq" -> check(pkg == "us.myong.openhealth.infrastructure.pgmq")
                "openhealth-infrastructure-mongodb" -> check(pkg == "us.myong.openhealth.infrastructure.mongodb")
                else -> error("No handwritten Kotlin in contracts")
            }
        }
    }
}

subprojects {
    val module = name
    val deps = configurations
    val checkDependencies = tasks.register("verifyModuleDependencies") {
        group = "verification"
        doLast {
            val direct = listOf("api", "implementation", "runtimeOnly", "compileOnly")
                .mapNotNull { deps.findByName(it) }.flatMap { it.dependencies }
            val edges = direct.filterIsInstance<ProjectDependency>().map { it.path.removePrefix(":") }.toSet()
            check(edges == boundaries.getValue(module)) { "Unexpected project dependencies in $module: $edges" }
            if (module == "openhealth-core") {
                check(direct.all { it.group == "org.jetbrains.kotlin" ||
                    (it.group == "us.myong.openhealth" && it.name == "openhealth-domain") })
            }
        }
    }
    verifyArchitecture.configure { dependsOn(checkDependencies) }
}
tasks.named("check") { dependsOn(verifyArchitecture) }
