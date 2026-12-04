# Overview

These additional module info files are for the non-modular applications.
The `module-info.java` file can be dynamically generated, but if there are requirements
for the module, those are not generated. This allows the repackage script
to take these as alternative `module-info.java` files instead. 

# Creation

See [this Stack Overflow question](https://stackoverflow.com/questions/77634820/how-to-create-a-module-info-class-file-and-add-it-to-the-jar)
for details on creating the baseline `module-info.java` file.

1.  Build the project to get the `jars` directory populated:

    ```
    $ ./gradlew clean build
    ```

2.  Identify the Jar files without a `module-info.class` file:

    ```
    $ for file in app/gui-javafx/build/jars/*.jar
      do
        if ! unzip -l $file module-info.class META-INF/versions/9/module-info.class &> /dev/null
        then
            echo $file
        fi
      done
    app/gui-javafx/build/jars/flowless-0.7.4.jar
    app/gui-javafx/build/jars/listenablefuture-9999.0-empty-to-avoid-conflict-with-guava.jar
    app/gui-javafx/build/jars/openpdf-4.0.0.jar
    app/gui-javafx/build/jars/reactfx-2.0-M5.jar
    app/gui-javafx/build/jars/richtextfx-0.11.7.jar
    app/gui-javafx/build/jars/undofx-2.1.1.jar
    app/gui-javafx/build/jars/wellbehavedfx-0.3.3.jar
    ```

3.  For each of the *new* Jar files:

    a.  First, generate the base `module-info.java` file:

        ```
        $ jdeps --ignore-missing-deps --multi-release 9 --generate-module-info . app/gui-javafx/build/jars/openpdf-4.0.0.jar
        Warning: --ignore-missing-deps specified. Missing dependencies from com.github.librepdf.openpdf are ignored
        writing to ./com.github.librepdf.openpdf/versions/9/module-info.java
        ```
        
        > Note that the `--multi-release 9` argument may or may not be required.

    b.  Copy the resulting `module-info.java` into the `app/gui-javafx/src/main/module-infos/MODULE.java` file
        (where MODULE is the module id).

    c.  Update the `repackage-non-module-jars.sh` and `repackage-non-module-jars.ps1` scripts with this Jar.

4.  Now the repetitive task of compile (need clean Jar files), build JavaFX distribution, install, test, fix, repeat.