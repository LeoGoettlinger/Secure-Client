#!/usr/bin/env bash
# Baut die Stubs, mit denen der Quellbaum ohne Minecraft und Fabric uebersetzt
# werden kann, und fuehrt danach die Tests aus.
#
#   bash scripts/run_local_tests.sh
#
# Der Gradle-Build in der CI ist die eigentliche Pruefung - er baut gegen die
# genauen Abhaengigkeiten von Fabric und Minecraft. Dieser Weg ist nur da, um
# schnell zu sehen, ob der Code ueberhaupt uebersetzt wird und die Tests
# gruen sind, ohne dass Gradle laufen muss.
#
# Der Weg braucht einen Java-Compiler (z. B. Eclipse JDT) und eine JRE:
#
#   ECJ=/pfad/zu/ecj.jar
#   JAVA=/pfad/zu/java
#
# Uebersetzt werden die gemeinsamen Klassen und der Client, ausgenommen die
# Bildschirme und den Einstiegspunkt - die brauchen das echte Minecraft.
set -euo pipefail

cd "$(dirname "$0")/.."

ECJ="${ECJ:-/tmp/jdt/package/jar/ctxo-jdt-analyzer-17.jar}"
JAVA="${JAVA:-/tmp/jdkroot/jdk4py/java-runtime/bin/java}"
STUBS="${STUBS:-/tmp/stubs}"
OUT="${OUT:-/tmp/sc-out}"
TOUT="${TOUT:-/tmp/sc-test-out}"
ROUT="${ROUT:-/tmp/sc-runner-out}"

bash scripts/build_stubs.sh "$STUBS" >/dev/null

# Uebersetzt die Quellen. Gibt die Fehlermeldungen aus und liefert 1, wenn
# etwas nicht uebersetzt wurde.
compile() {
	local target="$1"
	local classpath="$2"
	shift 2
	local output=""

	if [ -n "$classpath" ]; then
		output=$("$JAVA" -cp "$ECJ" org.eclipse.jdt.internal.compiler.batch.Main \
			-nowarn -proc:none -d "$target" -source 21 -target 21 -cp "$classpath" "$@" 2>&1 || true)
	else
		output=$("$JAVA" -cp "$ECJ" org.eclipse.jdt.internal.compiler.batch.Main \
			-nowarn -proc:none -d "$target" -source 21 -target 21 "$@" 2>&1 || true)
	fi

	if echo "$output" | grep -qE "ERROR|is specified more than once|cannot be resolved|Compilation failed"; then
		echo "$output" | head -40
		return 1
	fi

	return 0
}

rm -rf "$OUT" "$TOUT" "$ROUT"
mkdir -p "$OUT" "$TOUT" "$ROUT"

echo "Uebersetze die Stubs ..."

if ! compile "$STUBS/out" "" $(find "$STUBS/src" -name '*.java'); then
	echo "Uebersetzen fehlgeschlagen."
	exit 1
fi

echo "Uebersetze die gemeinsamen Klassen und den Client ..."

# Nur die Klassen, die die Sicherheitspruefung machen. Der Admin-Bildschirm
# braucht das echte Minecraft (Knöpfe, Layouts, Bildschirme) - dafuer ist der
# Gradle-Build da. Die Stubs decken aber genug ab, um auch den Admin-Bildschirm
# zu uebersetzen: so faellt ein Fehler in der Bildschirmlogik sofort auf.
CLIENT_SRC="src/client/java/com/samplecraft/secureclientadditions/client/AdminLayout.java
src/client/java/com/samplecraft/secureclientadditions/client/ArtefactChecker.java
src/client/java/com/samplecraft/secureclientadditions/client/InstalledArtefacts.java
src/client/java/com/samplecraft/secureclientadditions/client/ScResetter.java
src/client/java/com/samplecraft/secureclientadditions/client/ScSelfUpdate.java
src/client/java/com/samplecraft/secureclientadditions/client/AdminMenuAccess.java
src/client/java/com/samplecraft/secureclientadditions/client/ScAdminData.java
src/client/java/com/samplecraft/secureclientadditions/client/ScAdminScreen.java
src/client/java/com/samplecraft/secureclientadditions/client/AdminArtefacts.java"

if ! compile "$OUT" "$STUBS/out" \
	$(find src/main/java/com/samplecraft/secureclientadditions/config -name '*.java') \
	$(find src/main/java/com/samplecraft/secureclientadditions/net -name '*.java') \
	src/main/java/com/samplecraft/secureclientadditions/ArtefactRules.java \
	src/main/java/com/samplecraft/secureclientadditions/ArtefactOwner.java \
	src/main/java/com/samplecraft/secureclientadditions/ArtefactAction.java \
	src/main/java/com/samplecraft/secureclientadditions/ArtefactOwnership.java \
	src/main/java/com/samplecraft/secureclientadditions/AllowlistWriter.java \
	src/main/java/com/samplecraft/secureclientadditions/OfficialPack.java \
	src/main/java/com/samplecraft/secureclientadditions/AllowlistArtefacts.java \
	src/main/java/com/samplecraft/secureclientadditions/HashCache.java \
	src/main/java/com/samplecraft/secureclientadditions/ModPackCompare.java \
	src/main/java/com/samplecraft/secureclientadditions/CleanupHelper.java \
	src/main/java/com/samplecraft/secureclientadditions/FileBlocking.java \
	src/main/java/com/samplecraft/secureclientadditions/ModInfo.java \
	src/main/java/com/samplecraft/secureclientadditions/ModsFolder.java \
	src/main/java/com/samplecraft/secureclientadditions/JvmInjection.java \
	$(find src/main/java/com/samplecraft/secureclientadditions/server -name '*.java') \
	src/main/java/com/samplecraft/secureclientadditions/SecureClientAdditions.java \
	$CLIENT_SRC; then
	echo "Uebersetzen fehlgeschlagen."
	exit 1
fi

echo "Uebersetze die Tests ..."

if ! compile "$TOUT" "$STUBS/out:$OUT" \
	$(find src/test/java/com/samplecraft/secureclientadditions/config -name '*.java') \
	$(find src/test/java/com/samplecraft/secureclientadditions/net -name '*.java') \
	$(find src/test/java/com/samplecraft/secureclientadditions/client -name '*.java') \
	src/test/java/com/samplecraft/secureclientadditions/ArtefactRulesTest.java \
	src/test/java/com/samplecraft/secureclientadditions/HashCacheTest.java \
	src/test/java/com/samplecraft/secureclientadditions/AllowlistArtefactsTest.java \
	src/test/java/com/samplecraft/secureclientadditions/ArtefactOwnershipTest.java \
	src/test/java/com/samplecraft/secureclientadditions/AllowlistWriterTest.java \
	src/test/java/com/samplecraft/secureclientadditions/ModPackCompareTest.java \
	src/test/java/com/samplecraft/secureclientadditions/FileBlockingTest.java \
	src/test/java/com/samplecraft/secureclientadditions/CleanupHelperTest.java \
	src/test/java/com/samplecraft/secureclientadditions/ModInfoTest.java \
	src/test/java/com/samplecraft/secureclientadditions/ModsFolderTest.java \
	src/test/java/com/samplecraft/secureclientadditions/JvmInjectionTest.java \
	src/test/java/com/samplecraft/secureclientadditions/AdminLayoutTest.java; then
	echo "Uebersetzen fehlgeschlagen."
	exit 1
fi

compile "$ROUT" "$STUBS/out" scripts/localtest/Runner.java

echo "Fuehre die Tests aus ..."

"$JAVA" -cp "$ROUT:$STUBS/out:$TOUT:$OUT:src/test/resources" Runner \
	com.samplecraft.secureclientadditions.config.ScConfigTest \
	com.samplecraft.secureclientadditions.config.SelfUpdateTest \
	com.samplecraft.secureclientadditions.config.SelfUpdateReplaceTest \
	com.samplecraft.secureclientadditions.config.SelfUpdatePlanTest \
	com.samplecraft.secureclientadditions.config.NoRiskModulesTest \
	com.samplecraft.secureclientadditions.config.ScModPackTest \
	com.samplecraft.secureclientadditions.net.ModReportProofTest \
	com.samplecraft.secureclientadditions.net.ClientReportTest \
	com.samplecraft.secureclientadditions.net.ChallengeLedgerTest \
	com.samplecraft.secureclientadditions.net.ServerReportAuditTest \
	com.samplecraft.secureclientadditions.config.ServerAdminsTest \
	com.samplecraft.secureclientadditions.config.ConfigPathsTest \
	com.samplecraft.secureclientadditions.client.ArtefactCheckerTest \
	com.samplecraft.secureclientadditions.client.ScResetterTest \
	com.samplecraft.secureclientadditions.client.AdminMenuAccessTest \
	com.samplecraft.secureclientadditions.ArtefactRulesTest \
	com.samplecraft.secureclientadditions.HashCacheTest \
	com.samplecraft.secureclientadditions.AllowlistArtefactsTest \
	com.samplecraft.secureclientadditions.net.ServerArtefactAuditTest \
	com.samplecraft.secureclientadditions.net.ServerGateTest \
	com.samplecraft.secureclientadditions.net.ReportRoundTripTest \
	com.samplecraft.secureclientadditions.net.ServerReportCompletenessTest \
	com.samplecraft.secureclientadditions.client.AdminArtefactsTest \
	com.samplecraft.secureclientadditions.client.InstalledArtefactsTest \
	com.samplecraft.secureclientadditions.net.DraftRoundTripTest \
	com.samplecraft.secureclientadditions.ArtefactOwnershipTest \
	com.samplecraft.secureclientadditions.AllowlistWriterTest \
	com.samplecraft.secureclientadditions.ModPackCompareTest \
	com.samplecraft.secureclientadditions.FileBlockingTest \
	com.samplecraft.secureclientadditions.CleanupHelperTest \
	com.samplecraft.secureclientadditions.ModInfoTest \
	com.samplecraft.secureclientadditions.ModsFolderTest \
	com.samplecraft.secureclientadditions.JvmInjectionTest \
	com.samplecraft.secureclientadditions.AdminLayoutTest

echo
echo "Pruefe den Generator ..."

python3 scripts/test_generate_allowlist.py

echo "Pruefe den Checker ..."

python3 scripts/test_check_launcher.py

echo "Pruefe die Pruefung des Admin-Bildes ..."

python3 scripts/check_admin_preview.py --selbsttest

