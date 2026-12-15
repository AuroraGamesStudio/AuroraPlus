#!/usr/bin/env bash
# 不依赖 Gradle 的构建脚本：只用 JDK 21 的 javac + jar
# 用法：  JDK=/path/to/jdk21 LIBS=libs ./scripts/build.sh
set -euo pipefail
cd "$(dirname "$0")/.."
JDK="${JDK:-}"
[ -n "$JDK" ] && JAVAC="$JDK/bin/javac" && JAR="$JDK/bin/jar" || { JAVAC=javac; JAR=jar; }
LIBS="${LIBS:-libs}"
OUT="build/classes"
VERSION="1.9.0"

[ -d "$LIBS" ] || { echo "缺少依赖目录 $LIBS（放 paper-api、VaultAPI、sqlite-jdbc、mysql-connector、h2）"; exit 1; }
rm -rf "$OUT" && mkdir -p "$OUT" build
find src/main/java -name '*.java' > build/sources.txt
echo "编译 $(wc -l < build/sources.txt) 个源文件…"
"$JAVAC" -encoding UTF-8 -source 16 -target 16 -nowarn -cp "$LIBS/*" -d "$OUT" @build/sources.txt
cp -r src/main/resources/. "$OUT"/
printf 'Manifest-Version: 1.0\nImplementation-Title: AuroraPlus\nImplementation-Version: %s\n' "$VERSION" > build/MANIFEST.MF
"$JAR" cfm "build/AuroraPlus-$VERSION.jar" build/MANIFEST.MF -C "$OUT" .
echo "产物：build/AuroraPlus-$VERSION.jar"
