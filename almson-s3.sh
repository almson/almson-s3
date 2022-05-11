#!/bin/bash
echo "Script for compatibility with mount.fuse, which delegates to an executable."
echo "Received args: " $@
java -jar target/almson-s3.jar $@
