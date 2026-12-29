// Managed by openhealth-dev-rules.
val boundaries = mapOf(
    "openhealth-core" to emptySet(),
    "openhealth-contracts" to emptySet(),
    "openhealth-core-infrastructure-jdbc" to setOf("openhealth-core", "openhealth-contracts"),
    "openhealth-api-dicom" to setOf("openhealth-core"),
    "openhealth-api-fhir" to setOf("openhealth-core"),
    "openhealth-api-measurements" to setOf("openhealth-core"),
    "openhealth-api" to setOf("openhealth-api-dicom", "openhealth-api-fhir", "openhealth-api-measurements", "openhealth-core", "openhealth-contracts", "openhealth-core-infrastructure-jdbc"),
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
            when (module) {
                "openhealth-core" -> {
                    check(pkg.startsWith("us.myong.openhealth.core.") &&
                        (pkg.endsWith(".domain") || pkg.endsWith(".infrastructure.repository")))
                    check(imports.all { name -> listOf("kotlin.", "java.", "us.myong.openhealth.core.",
                        "us.myong.openhealth.domain.").any { name.startsWith(it) } }) { "Outward dependency in ${file.name}" }
                }
                "openhealth-api", "openhealth-api-dicom", "openhealth-api-fhir", "openhealth-api-measurements" -> {
                    if (module != "openhealth-api") {
                        check(pkg.startsWith("us.myong.openhealth.api." + module.removePrefix("openhealth-api-") + "."))
                    }
                    check(pkg.startsWith("us.myong.openhealth.api"))
                    if (pkg.endsWith(".query")) check(imports.none { ".command." in it } &&
                        lines.none { ".append(" in it || ".change(" in it }) { "Write in ${file.name}" }
                }
                "openhealth-core-infrastructure-jdbc" -> check(pkg.endsWith(".infrastructure.jdbc"))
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
