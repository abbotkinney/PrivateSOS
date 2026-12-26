Run from the repository root:
```sh
kotlinc app/src/main/java/org/privatesos/core/*.kt core-tests/HopRouterTest.kt -include-runtime -d tests.jar
java -jar tests.jar
```
