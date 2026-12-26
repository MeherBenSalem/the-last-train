"""Tests the train simulation without the game: compiles SimTest.java against the built classes and runs it.

    ./gradlew classes && python tools/modelkit/trainsys/sim_test/run.py
"""
import os
import subprocess
import sys
import tempfile

HERE = os.path.dirname(os.path.abspath(__file__))
ROOT = os.path.abspath(os.path.join(HERE, "..", "..", "..", ".."))
JDK = os.environ.get("JAVA_HOME", "C:/Program Files/Java/jdk-21")
listed = open(f"{ROOT}/build/moddev/clientRunClasspath.txt").read().replace('"', "").replace("\\\\", "/")
gson = next(p for p in listed.replace("\n", ";").split(";") if "/gson-" in p.replace("\\", "/"))
cp = os.pathsep.join([f"{ROOT}/build/classes/java/main", f"{ROOT}/build/resources/main", gson])
with tempfile.TemporaryDirectory() as out:
    subprocess.run([f"{JDK}/bin/javac", "-encoding", "UTF-8", "-d", out, "-cp", cp, f"{HERE}/SimTest.java"], check=True)
    sys.exit(subprocess.run([f"{JDK}/bin/java", "-cp", out + os.pathsep + cp, "com.thelasttrain.mechanical.sim.SimTest"]).returncode)
