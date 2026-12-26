#!/usr/bin/env just --justfile

# maven build without tests
build:
   mvn -DskipTests clean package

# start spring boot
start:
   docker compose up -d --build

stop:
   docker compose down

restart:
    just stop && just start
           
# dump compile dependencies to dependencies.txt
dependencies:
  mvn dependency:tree -Dscope=compile > dependencies.txt

# dump dependencies updates to updates.txt
updates:
  mvn versions:display-dependency-updates > updates.txt

reset-users:
    docker compose exec postgres psql -U simplyfile -d simplyfile -c 'DROP TABLE "users" CASCADE;' &> /dev/null && echo "=== Users cleared ===" || echo "Users could not be cleared, maybe they are already gone?"