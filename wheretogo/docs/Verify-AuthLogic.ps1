param(
    [string]$JavaHome = 'D:\program files\Android Studio\jbr',
    [string]$DependencyCache = "$env:USERPROFILE\.gradle\caches\modules-2\files-2.1"
)

# Read existing dependency JARs without invoking Gradle or changing its cache.
# This verifies only the pure JVM account logic, not the Android app or Room.
$ErrorActionPreference = 'Stop'
$projectRoot = Split-Path -Parent $PSScriptRoot
$javaExecutable = Join-Path $JavaHome 'bin\java.exe'
if (!(Test-Path -LiteralPath $javaExecutable)) { throw "Java not found: $javaExecutable" }

function Find-DependencyJar([string]$RelativePath, [string]$FileName) {
    $jar = Get-ChildItem -LiteralPath (Join-Path $DependencyCache $RelativePath) -Recurse -Filter $FileName |
        Select-Object -First 1
    if (!$jar) { throw "Missing local dependency: $RelativePath / $FileName" }
    return $jar.FullName
}

$compiler = Find-DependencyJar 'org.jetbrains.kotlin/kotlin-compiler-embeddable' 'kotlin-compiler-embeddable-2.2.10.jar'
$stdlib = Find-DependencyJar 'org.jetbrains.kotlin/kotlin-stdlib' 'kotlin-stdlib-2.2.10.jar'
$reflect = Find-DependencyJar 'org.jetbrains.kotlin/kotlin-reflect/1.6.10' 'kotlin-reflect-1.6.10.jar'
$coroutines = Find-DependencyJar 'org.jetbrains.kotlinx/kotlinx-coroutines-core-jvm/1.8.0' 'kotlinx-coroutines-core-jvm-1.8.0.jar'
$annotations = Find-DependencyJar 'org.jetbrains/annotations/13.0' 'annotations-13.0.jar'
$junit = Find-DependencyJar 'junit/junit' 'junit-4.13.2.jar'
$hamcrest = Find-DependencyJar 'org.hamcrest/hamcrest-core' 'hamcrest-core-1.3.jar'
$compilerClasspath = @($compiler, $stdlib, $reflect, $coroutines, $annotations) -join ';'
$testClasspath = @($stdlib, $junit, $hamcrest) -join ';'
$outputJar = Join-Path ([IO.Path]::GetTempPath()) ('wheretogo-auth-tests-' + [Guid]::NewGuid().ToString('N') + '.jar')
$sources = @(
    'app/src/main/java/com/example/wheretogo/auth/AccountRules.kt',
    'app/src/main/java/com/example/wheretogo/auth/PasswordHasher.kt',
    'app/src/test/java/com/example/wheretogo/auth/AccountRulesTest.kt',
    'app/src/test/java/com/example/wheretogo/auth/PasswordHasherTest.kt'
) | ForEach-Object { Join-Path $projectRoot $_ }

& $javaExecutable -cp $compilerClasspath org.jetbrains.kotlin.cli.jvm.K2JVMCompiler `
    -no-stdlib -no-reflect -jvm-target 11 -classpath $testClasspath -d $outputJar @sources
if ($LASTEXITCODE -ne 0) { throw 'Standalone Kotlin test compilation failed' }
& $javaExecutable -cp ($outputJar + ';' + $testClasspath) org.junit.runner.JUnitCore `
    com.example.wheretogo.auth.AccountRulesTest com.example.wheretogo.auth.PasswordHasherTest
if ($LASTEXITCODE -ne 0) { throw 'JUnit tests failed' }
Write-Output "Test artifact: $outputJar"
