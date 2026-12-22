/*
 * Licensed to the Apache Software Foundation (ASF) under one
 * or more contributor license agreements.  See the NOTICE file
 * distributed with this work for additional information
 * regarding copyright ownership.  The ASF licenses this file
 * to you under the Apache License, Version 2.0 (the
 * "License"); you may not use this file except in compliance
 * with the License.  You may obtain a copy of the License at
 *
 *   http://www.apache.org/licenses/LICENSE-2.0
 *
 * Unless required by applicable law or agreed to in writing,
 * software distributed under the License is distributed on an
 * "AS IS" BASIS, WITHOUT WARRANTIES OR CONDITIONS OF ANY
 * KIND, either express or implied.  See the License for the
 * specific language governing permissions and limitations
 * under the License.
 */
package org.apache.maven.plugins.jlink;

import javax.tools.ToolProvider;

import java.io.File;
import java.io.IOException;
import java.lang.reflect.Field;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Collections;
import java.util.jar.Attributes;
import java.util.jar.JarEntry;
import java.util.jar.JarOutputStream;
import java.util.jar.Manifest;

import org.apache.maven.artifact.Artifact;
import org.apache.maven.project.MavenProject;
import org.apache.maven.toolchain.ToolchainManager;
import org.apache.maven.toolchain.java.JavaToolchainImpl;
import org.codehaus.plexus.languages.java.jpms.LocationManager;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

class JLinkMojoToolchainReleaseTest {

    @TempDir
    Path tempDir;

    @Test
    void resolvesMultiReleaseDescriptorsForTheToolchainRelease() throws Exception {
        // a toolchain JDK newer than any JDK running this test
        Path jdkHome = Files.createDirectory(tempDir.resolve("jdk"));
        Files.write(jdkHome.resolve("release"), Collections.singletonList("JAVA_VERSION=\"99.0.1\""));
        File dependency = multiReleaseJar(99);

        JavaToolchainImpl toolchain = mock(JavaToolchainImpl.class);
        when(toolchain.getJavaHome()).thenReturn(jdkHome.toString());
        ToolchainManager toolchainManager = mock(ToolchainManager.class);
        when(toolchainManager.getToolchainFromBuildContext(eq("jdk"), any())).thenReturn(toolchain);

        Artifact artifact = mock(Artifact.class);
        when(artifact.getFile()).thenReturn(dependency);
        MavenProject project = mock(MavenProject.class);
        when(project.getArtifacts()).thenReturn(Collections.singleton(artifact));

        JLinkMojo mojo = new JLinkMojo(null, toolchainManager, null, new LocationManager());
        setField(AbstractJLinkMojo.class, mojo, "project", project);
        setField(
                JLinkMojo.class,
                mojo,
                "outputDirectory",
                tempDir.resolve("classes").toFile());

        assertThat(mojo.getModulePathElements()).containsOnlyKeys("dep").containsValue(dependency);
    }

    /** A jar whose only module descriptor is {@code META-INF/versions/<release>/module-info.class}. */
    private File multiReleaseJar(int release) throws IOException {
        Path source = Files.createDirectory(tempDir.resolve("src")).resolve("module-info.java");
        Files.write(source, Collections.singletonList("module dep {}"));
        Path classes = tempDir.resolve("dep-classes");
        assertThat(ToolProvider.getSystemJavaCompiler()
                        .run(null, null, null, "-d", classes.toString(), source.toString()))
                .isZero();

        Manifest manifest = new Manifest();
        manifest.getMainAttributes().put(Attributes.Name.MANIFEST_VERSION, "1.0");
        manifest.getMainAttributes().putValue("Multi-Release", "true");
        Path jar = tempDir.resolve("dependency.jar");
        try (JarOutputStream out = new JarOutputStream(Files.newOutputStream(jar), manifest)) {
            out.putNextEntry(new JarEntry("META-INF/versions/" + release + "/module-info.class"));
            Files.copy(classes.resolve("module-info.class"), out);
        }
        return jar.toFile();
    }

    private static void setField(Class<?> type, Object target, String name, Object value) throws Exception {
        Field field = type.getDeclaredField(name);
        field.setAccessible(true);
        field.set(target, value);
    }
}
