plugins {
    `java-library`
}

java {
    // Java 17 so the Android app can use it directly (records need AGP 8+ desugaring).
    sourceCompatibility = JavaVersion.VERSION_17
    targetCompatibility = JavaVersion.VERSION_17
}

// No dependencies on purpose: the same engine runs on the phone, on your machine and in CI.

tasks.register<JavaExec>("checkRules") {
    group = "verification"
    description = "Checks every rules file against the fixtures."
    classpath = sourceSets["test"].runtimeClasspath
    mainClass.set("com.trolleytrends.rules.RuleTestRunner")
    args = listOf(rootDir.absolutePath)
}

tasks.named("check") { dependsOn("checkRules") }
