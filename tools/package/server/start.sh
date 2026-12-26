#!/usr/bin/env sh
# Starts The Last Train server. The first start downloads what is missing.
cd "$(dirname "$0")" || exit 1
if [ -n "$JAVA_HOME" ]; then JAVA_EXE="$JAVA_HOME/bin/java"; else JAVA_EXE=java; fi
"$JAVA_EXE" -jar setup/setup.jar @NEOFORGE@ || { echo "The server was not started. Java 21 is needed: https://adoptium.net"; exit 1; }
exec "$JAVA_EXE" @user_jvm_args.txt @libraries/net/neoforged/neoforge/@NEOFORGE@/unix_args.txt nogui
