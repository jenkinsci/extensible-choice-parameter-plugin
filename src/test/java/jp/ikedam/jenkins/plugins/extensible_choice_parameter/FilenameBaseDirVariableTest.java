/*
 * The MIT License
 *
 * Copyright (c) 2026 Jenkins contributors
 *
 * Permission is hereby granted, free of charge, to any person obtaining a copy
 * of this software and associated documentation files (the "Software"), to deal
 * in the Software without restriction, including without limitation the rights
 * to use, copy, modify, merge, publish, distribute, sublicense, and/or sell
 * copies of the Software, and to permit persons to whom the Software is
 * furnished to do so, subject to the following conditions:
 *
 * The above copyright notice and this permission notice shall be included in
 * all copies or substantial portions of the Software.
 *
 * THE SOFTWARE IS PROVIDED "AS IS", WITHOUT WARRANTY OF ANY KIND, EXPRESS OR
 * IMPLIED, INCLUDING BUT NOT LIMITED TO THE WARRANTIES OF MERCHANTABILITY,
 * FITNESS FOR A PARTICULAR PURPOSE AND NONINFRINGEMENT. IN NO EVENT SHALL THE
 * AUTHORS OR COPYRIGHT HOLDERS BE LIABLE FOR ANY CLAIM, DAMAGES OR OTHER
 * LIABILITY, WHETHER IN AN ACTION OF CONTRACT, TORT OR OTHERWISE, ARISING FROM,
 * OUT OF OR IN CONNECTION WITH THE SOFTWARE OR THE USE OR OTHER DEALINGS IN
 * THE SOFTWARE.
 */
package jp.ikedam.jenkins.plugins.extensible_choice_parameter;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertNull;

import hudson.EnvVars;
import hudson.model.FreeStyleProject;
import hudson.model.ParametersAction;
import hudson.model.ParametersDefinitionProperty;
import hudson.model.StringParameterValue;
import hudson.model.TaskListener;
import hudson.util.FormValidation;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Collections;
import jenkins.model.Jenkins;
import jp.ikedam.jenkins.plugins.extensible_choice_parameter.FilenameChoiceListProvider.EmptyChoiceType;
import jp.ikedam.jenkins.plugins.extensible_choice_parameter.FilenameChoiceListProvider.ScanType;
import org.jenkinsci.plugins.workflow.job.WorkflowJob;
import org.jenkinsci.plugins.workflow.job.WorkflowRun;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.jvnet.hudson.test.CaptureEnvironmentBuilder;
import org.jvnet.hudson.test.Issue;
import org.jvnet.hudson.test.JenkinsRule;
import org.jvnet.hudson.test.junit.jupiter.WithJenkins;

/**
 * Verifies exposing {@link FilenameChoiceListProvider#getBaseDirPath()} as a build environment variable
 * (JENKINS-73798).
 */
@WithJenkins
@Issue("JENKINS-73798")
class FilenameBaseDirVariableTest {

    private JenkinsRule j;

    @BeforeEach
    void setUp(JenkinsRule rule) {
        j = rule;
    }

    @Test
    void setterNormalizesBlankAndTrims() {
        FilenameChoiceListProvider provider =
                new FilenameChoiceListProvider("/some/path", "**/*", "", ScanType.File, false, EmptyChoiceType.None);
        assertNull(provider.getBaseDirVariableName());

        provider.setBaseDirVariableName("  MY_BASE_DIR  ");
        assertEquals("MY_BASE_DIR", provider.getBaseDirVariableName());

        provider.setBaseDirVariableName("   ");
        assertNull(provider.getBaseDirVariableName());

        provider.setBaseDirVariableName("");
        assertNull(provider.getBaseDirVariableName());
    }

    @Test
    void descriptorValidatesBaseDirVariableName() {
        FilenameChoiceListProvider.DescriptorImpl descriptor =
                Jenkins.get().getDescriptorByType(FilenameChoiceListProvider.DescriptorImpl.class);

        assertEquals(FormValidation.Kind.OK, descriptor.doCheckBaseDirVariableName(null).kind);
        assertEquals(FormValidation.Kind.OK, descriptor.doCheckBaseDirVariableName("").kind);
        assertEquals(FormValidation.Kind.OK, descriptor.doCheckBaseDirVariableName("   ").kind);
        assertEquals(FormValidation.Kind.OK, descriptor.doCheckBaseDirVariableName("CONFIG_BASE_DIR").kind);
        assertEquals(FormValidation.Kind.OK, descriptor.doCheckBaseDirVariableName("  _dir_1  ").kind);
        assertEquals(FormValidation.Kind.WARNING, descriptor.doCheckBaseDirVariableName("bad name").kind);
        assertEquals(FormValidation.Kind.WARNING, descriptor.doCheckBaseDirVariableName("a-b").kind);
    }

    @Test
    void configRoundTripPreservesBaseDirVariableName() throws Exception {
        FreeStyleProject p = j.createFreeStyleProject("filename-var-roundtrip");
        FilenameChoiceListProvider expected =
                new FilenameChoiceListProvider("/opt/configs", "*.xml", "", ScanType.File, false, EmptyChoiceType.None);
        expected.setBaseDirVariableName("CONFIG_BASE_DIR");
        p.addProperty(new ParametersDefinitionProperty(
                new ExtensibleChoiceParameterDefinition("CONFIG_FILE", expected, false, "Config file")));

        j.submit(j.createWebClient().getPage(p, "configure").getFormByName("config"));

        FilenameChoiceListProvider saved = (FilenameChoiceListProvider) ((ExtensibleChoiceParameterDefinition)
                        p.getProperty(ParametersDefinitionProperty.class).getParameterDefinition("CONFIG_FILE"))
                .getChoiceListProvider();
        assertEquals("CONFIG_BASE_DIR", saved.getBaseDirVariableName());
        j.assertEqualDataBoundBeans(expected, saved);
    }

    @Test
    void freestyleBuildExposesBaseDirVariable(@TempDir Path tempDir) throws Exception {
        Files.writeString(tempDir.resolve("app.xml"), "<app/>", StandardCharsets.UTF_8);
        String baseDir = tempDir.toAbsolutePath().toString();

        FreeStyleProject p = j.createFreeStyleProject("freestyle-base-dir-env");
        FilenameChoiceListProvider provider =
                new FilenameChoiceListProvider(baseDir, "*.xml", "", ScanType.File, false, EmptyChoiceType.None);
        provider.setBaseDirVariableName("CONFIG_BASE_DIR");
        p.addProperty(new ParametersDefinitionProperty(
                new ExtensibleChoiceParameterDefinition("CONFIG_FILE", provider, false, "Config file")));

        CaptureEnvironmentBuilder ceb = new CaptureEnvironmentBuilder();
        p.getBuildersList().add(ceb);

        j.assertBuildStatusSuccess(
                p.scheduleBuild2(0, new ParametersAction(new StringParameterValue("CONFIG_FILE", "app.xml"))));

        EnvVars env = ceb.getEnvVars();
        assertEquals("app.xml", env.get("CONFIG_FILE"));
        assertEquals(baseDir, env.get("CONFIG_BASE_DIR"));
    }

    @Test
    void freestyleBuildExposesRelativeBaseDirAsConfigured() throws Exception {
        Path relDir = Jenkins.get().getRootDir().toPath().resolve("rel-choice-dir");
        Files.createDirectories(relDir);
        Files.writeString(relDir.resolve("item.txt"), "hello", StandardCharsets.UTF_8);

        FreeStyleProject p = j.createFreeStyleProject("freestyle-rel-base-dir");
        FilenameChoiceListProvider provider = new FilenameChoiceListProvider(
                "rel-choice-dir", "*.txt", "", ScanType.File, false, EmptyChoiceType.None);
        provider.setBaseDirVariableName("REL_BASE_DIR");
        p.addProperty(new ParametersDefinitionProperty(
                new ExtensibleChoiceParameterDefinition("ITEM_FILE", provider, false, "Item")));

        CaptureEnvironmentBuilder ceb = new CaptureEnvironmentBuilder();
        p.getBuildersList().add(ceb);

        j.assertBuildStatusSuccess(
                p.scheduleBuild2(0, new ParametersAction(new StringParameterValue("ITEM_FILE", "item.txt"))));

        assertEquals("rel-choice-dir", ceb.getEnvVars().get("REL_BASE_DIR"));
    }

    @Test
    void unsetBaseDirVariableNameExportsNothing(@TempDir Path tempDir) throws Exception {
        Files.writeString(tempDir.resolve("a.txt"), "a", StandardCharsets.UTF_8);
        FreeStyleProject p = j.createFreeStyleProject("freestyle-no-base-dir-var");
        FilenameChoiceListProvider provider = new FilenameChoiceListProvider(
                tempDir.toAbsolutePath().toString(), "*.txt", "", ScanType.File, false, EmptyChoiceType.None);
        p.addProperty(new ParametersDefinitionProperty(
                new ExtensibleChoiceParameterDefinition("MY_FILE", provider, false, "File")));

        CaptureEnvironmentBuilder ceb = new CaptureEnvironmentBuilder();
        p.getBuildersList().add(ceb);

        j.assertBuildStatusSuccess(
                p.scheduleBuild2(0, new ParametersAction(new StringParameterValue("MY_FILE", "a.txt"))));

        assertEquals("a.txt", ceb.getEnvVars().get("MY_FILE"));
        assertFalse(ceb.getEnvVars().containsKey("MY_FILE_BASE_DIR"));
    }

    @Test
    void doesNotOverwriteExistingEnvironmentVariable(@TempDir Path tempDir) throws Exception {
        Files.writeString(tempDir.resolve("a.txt"), "a", StandardCharsets.UTF_8);
        String baseDir = tempDir.toAbsolutePath().toString();

        FreeStyleProject p = j.createFreeStyleProject("freestyle-no-overwrite");
        FilenameChoiceListProvider provider =
                new FilenameChoiceListProvider(baseDir, "*.txt", "", ScanType.File, false, EmptyChoiceType.None);
        provider.setBaseDirVariableName("BUILD_NUMBER");
        p.addProperty(new ParametersDefinitionProperty(
                new ExtensibleChoiceParameterDefinition("MY_FILE", provider, false, "File")));

        CaptureEnvironmentBuilder ceb = new CaptureEnvironmentBuilder();
        p.getBuildersList().add(ceb);

        j.assertBuildStatusSuccess(
                p.scheduleBuild2(0, new ParametersAction(new StringParameterValue("MY_FILE", "a.txt"))));

        assertEquals("1", ceb.getEnvVars().get("BUILD_NUMBER"));
        assertNotEquals(baseDir, ceb.getEnvVars().get("BUILD_NUMBER"));
    }

    @Test
    void disabledProviderDoesNotExportBaseDirVariable(@TempDir Path tempDir) throws Exception {
        Files.writeString(tempDir.resolve("a.txt"), "a", StandardCharsets.UTF_8);
        ExtensibleChoiceParameterDefinition.DescriptorImpl paramDesc =
                Jenkins.get().getDescriptorByType(ExtensibleChoiceParameterDefinition.DescriptorImpl.class);
        FilenameChoiceListProvider.DescriptorImpl fileDesc =
                Jenkins.get().getDescriptorByType(FilenameChoiceListProvider.DescriptorImpl.class);
        paramDesc.setChoiceListEnabledMap(Collections.singletonMap(fileDesc.getId(), Boolean.FALSE));

        FreeStyleProject p = j.createFreeStyleProject("freestyle-disabled-provider");
        FilenameChoiceListProvider provider = new FilenameChoiceListProvider(
                tempDir.toAbsolutePath().toString(), "*.txt", "", ScanType.File, false, EmptyChoiceType.None);
        provider.setBaseDirVariableName("DISABLED_BASE_DIR");
        p.addProperty(new ParametersDefinitionProperty(
                new ExtensibleChoiceParameterDefinition("MY_FILE", provider, true, "File")));

        CaptureEnvironmentBuilder ceb = new CaptureEnvironmentBuilder();
        p.getBuildersList().add(ceb);

        j.assertBuildStatusSuccess(
                p.scheduleBuild2(0, new ParametersAction(new StringParameterValue("MY_FILE", "a.txt"))));

        assertFalse(ceb.getEnvVars().containsKey("DISABLED_BASE_DIR"));
    }

    @Test
    void pipelineBuildExposesBaseDirVariable(@TempDir Path tempDir) throws Exception {
        Files.writeString(tempDir.resolve("deploy.yaml"), "kind: App", StandardCharsets.UTF_8);
        String baseDir = tempDir.toAbsolutePath().toString();

        WorkflowJob job = j.createProject(WorkflowJob.class, "pipeline-base-dir-env");
        FilenameChoiceListProvider provider =
                new FilenameChoiceListProvider(baseDir, "*.yaml", "", ScanType.File, false, EmptyChoiceType.None);
        provider.setBaseDirVariableName("DEPLOY_BASE_DIR");
        job.addProperty(new ParametersDefinitionProperty(
                new ExtensibleChoiceParameterDefinition("MANIFEST", provider, false, "Manifest")));
        job.setDefinition(new PipelineAddEditedValueTest.StubFlowDefinition(false));

        WorkflowRun run = j.assertBuildStatusSuccess(
                job.scheduleBuild2(0, new ParametersAction(new StringParameterValue("MANIFEST", "deploy.yaml"))));
        j.waitUntilNoActivity();

        EnvVars env = run.getEnvironment(TaskListener.NULL);
        assertEquals("deploy.yaml", env.get("MANIFEST"));
        assertEquals(baseDir, env.get("DEPLOY_BASE_DIR"));
    }
}
