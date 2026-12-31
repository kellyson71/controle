import java.util.Properties
plugins { id("com.android.application") }
val senhas = Properties().apply { rootProject.file("pessoal.properties").takeIf { it.exists() && !project.hasProperty("publico") }?.reader()?.use { load(it) } }
fun texto(s: String) = "\"" + s.replace("\\", "\\\\").replace("\"", "\\\"").replace("\n", "\\n") + "\""
// Uma linha para cada: nome, endereço, usuário e senha. Vazio na versão pública.
fun maquina(k: String) = if (senhas.getProperty("$k.ip") == null) "" else listOf("nome", "ip", "usuario", "senha").joinToString("\n") { senhas.getProperty("$k.$it", "") }
val versao = file("../versao.txt").readText().trim()
android {
    buildFeatures { buildConfig = true }
    namespace = "br.kr.controle"
    compileSdk = 37
    defaultConfig {
        applicationId = "br.kr.controle"
        minSdk = 31; targetSdk = 36
        versionName = versao; versionCode = versao.split('.').map { it.toInt() }.let { it[0] * 10000 + it[1] * 100 + (it.getOrNull(2) ?: 0) }
        buildConfigField("String", "REPO", "\"kellyson71/controle\"")
    }
    buildTypes {
        release {
            for (k in listOf("MAC", "PC")) buildConfigField("String", k, texto(maquina(k.lowercase())))
            isMinifyEnabled = true; isShrinkResources = true
            proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"))
            signingConfig = signingConfigs.getByName("debug")
        }
        debug { applicationIdSuffix = ".teste"; for (k in listOf("MAC", "PC")) buildConfigField("String", k, texto("")) }
    }
    compileOptions { sourceCompatibility = JavaVersion.VERSION_17; targetCompatibility = JavaVersion.VERSION_17 }
}
// Só português: os textos da biblioteca em outras línguas ficam fora.
android.androidResources { localeFilters += "pt-rBR" }
dependencies { implementation("com.google.android.material:material:1.14.0"); testImplementation("junit:junit:4.13.2") }
