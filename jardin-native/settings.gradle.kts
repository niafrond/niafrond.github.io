// Miroir facultatif de Maven Central (variable MAVEN_CENTRAL_MIRROR, ex. réseau où repo.maven.apache.org répond 429) ; sans variable : comportement inchangé.
pluginManagement { repositories { google(); System.getenv("MAVEN_CENTRAL_MIRROR")?.let { maven(it) }; mavenCentral(); gradlePluginPortal() } }
dependencyResolutionManagement { repositories { google(); System.getenv("MAVEN_CENTRAL_MIRROR")?.let { maven(it) }; mavenCentral() } }
rootProject.name = "jardin-native"
include(":core")
// Le module Android n'est inclus que si un SDK Android est disponible (CI, poste de dev) ; le noyau se teste sans.
if (System.getenv("ANDROID_HOME") != null || System.getenv("ANDROID_SDK_ROOT") != null || file("local.properties").exists()) include(":app")
