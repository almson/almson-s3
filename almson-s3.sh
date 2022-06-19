#!/bin/bash
echo "Script for compatibility with mount.fuse, which delegates to an executable."
echo "Received args: " $@
java --add-exports=java.base/jdk.internal.access=ALL-UNNAMED -Dorg.slf4j.simpleLogger.defaultLogLevel=debug -jar target/almson-s3.jar $@
