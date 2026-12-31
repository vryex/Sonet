plugins {
    alias(libs.plugins.android.application) apply false
    alias(libs.plugins.android.library) apply false
    alias(libs.plugins.kotlin.compose) apply false
    alias(libs.plugins.kotlin.jvm) apply false
    alias(libs.plugins.kotlin.serialization) apply false
}

// En CI los logs no siempre se pueden leer: los fallos de test salen como
// anotación de GitHub Actions para verlos sin descargar el log completo.
subprojects {
    tasks.withType<org.gradle.api.tasks.testing.Test>().configureEach {
        testLogging {
            events("failed")
            exceptionFormat = org.gradle.api.tasks.testing.logging.TestExceptionFormat.FULL
        }
    }
}

gradle.buildFinished {
    val f = failure
    if (f != null) {
        var c: Throwable? = f
        val chain = StringBuilder()
        while (c != null) {
            chain.append(c.javaClass.simpleName).append(": ")
                .append(c.message?.replace("\n", " ")?.take(400)).append(" <- ")
            c = c.cause
        }
        println("::error::BUILD FALLO: $chain")
    }
}
// Imprime los tests fallidos (de los XML de resultados) como anotaciones,
// corriendo como finalizer para que salga aunque el task de test falle.
subprojects {
    val printTestFailures = tasks.register("printTestFailures") {
        doLast {
            val dir = layout.buildDirectory.dir("test-results").get().asFile
            if (dir.exists()) {
                dir.walkTopDown().filter { it.extension == "xml" }.forEach { f ->
                    val text = f.readText()
                    if (text.contains("<failure") || text.contains("<error")) {
                        val name = Regex("""testcase name="([^"]+)" classname="([^"]+)"""")
                            .findAll(text).map { it.groupValues[2] + "." + it.groupValues[1] }
                        val msgs = Regex("""<(?:failure|error) message="([^"]{0,200})"""")
                            .findAll(text).map { it.groupValues[1] }
                        System.out.println(
                            "::error::FALLO en ${f.name}: " +
                                name.joinToString(", ") + " :: " + msgs.joinToString(" | ")
                        )
                    }
                }
            }
        }
    }
    tasks.withType<org.gradle.api.tasks.testing.Test>().configureEach {
        finalizedBy(printTestFailures)
    }
}
