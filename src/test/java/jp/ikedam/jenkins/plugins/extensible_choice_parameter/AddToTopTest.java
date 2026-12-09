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
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import hudson.model.FreeStyleProject;
import hudson.model.ParameterValue;
import hudson.model.ParametersAction;
import hudson.model.ParametersDefinitionProperty;
import hudson.model.StringParameterValue;
import java.util.Arrays;
import java.util.Collections;
import jenkins.model.Jenkins;
import jp.ikedam.jenkins.plugins.extensible_choice_parameter.AddEditedChoiceListProvider.WhenToAdd;
import org.jenkinsci.plugins.workflow.job.WorkflowJob;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.jvnet.hudson.test.Issue;
import org.jvnet.hudson.test.JenkinsRule;
import org.jvnet.hudson.test.junit.jupiter.WithJenkins;

/**
 * Verifies the "Add to Top" option (JENKINS-28473) for {@link AddEditedChoiceListProvider} implementations.
 */
@WithJenkins
@Issue("JENKINS-28473")
class AddToTopTest {

    private JenkinsRule j;

    @BeforeEach
    void setUp(JenkinsRule rule) {
        j = rule;
    }

    private GlobalTextareaChoiceListProvider.DescriptorImpl getGlobalDescriptor() {
        return (GlobalTextareaChoiceListProvider.DescriptorImpl)
                Jenkins.get().getDescriptorOrDie(GlobalTextareaChoiceListProvider.class);
    }

    @Test
    void globalEntryAddEditedValueRespectsAddToTopFlag() {
        GlobalTextareaChoiceListEntry entry = new GlobalTextareaChoiceListEntry("versions", "v1\nv2", true);
        entry.addEditedValue("v3");
        assertEquals(Arrays.asList("v1", "v2", "v3"), entry.getChoiceList());

        entry.addEditedValue("v0", true);
        assertEquals(Arrays.asList("v0", "v1", "v2", "v3"), entry.getChoiceList());

        entry.addEditedValue("v4", false);
        assertEquals(Arrays.asList("v0", "v1", "v2", "v3", "v4"), entry.getChoiceList());
    }

    @Test
    void textareaConfigRoundTripPreservesAddToTop() throws Exception {
        FreeStyleProject p = j.createFreeStyleProject("textarea-roundtrip");
        TextareaChoiceListProvider provider =
                new TextareaChoiceListProvider("a\nb\nc", null, true, WhenToAdd.Triggered);
        provider.setAddToTop(true);
        p.addProperty(new ParametersDefinitionProperty(
                new ExtensibleChoiceParameterDefinition("CHOICE", provider, true, "desc")));

        j.submit(j.createWebClient().getPage(p, "configure").getFormByName("config"));

        TextareaChoiceListProvider saved = (TextareaChoiceListProvider) ((ExtensibleChoiceParameterDefinition)
                        p.getProperty(ParametersDefinitionProperty.class).getParameterDefinition("CHOICE"))
                .getChoiceListProvider();
        assertTrue(saved.isAddEditedValue());
        assertEquals(WhenToAdd.Triggered, saved.getWhenToAdd());
        assertTrue(saved.isAddToTop());
        j.assertEqualDataBoundBeans(provider, saved);
    }

    @Test
    void globalConfigRoundTripPreservesAddToTop() throws Exception {
        GlobalTextareaChoiceListProvider.DescriptorImpl descriptor = getGlobalDescriptor();
        descriptor.setChoiceListEntryList(
                Collections.singletonList(new GlobalTextareaChoiceListEntry("shared", "x\ny", true)));
        descriptor.save();

        FreeStyleProject p = j.createFreeStyleProject("global-roundtrip");
        GlobalTextareaChoiceListProvider provider =
                new GlobalTextareaChoiceListProvider("shared", null, true, WhenToAdd.CompletedStable);
        provider.setAddToTop(true);
        p.addProperty(new ParametersDefinitionProperty(
                new ExtensibleChoiceParameterDefinition("SHARED", provider, true, "desc")));

        j.submit(j.createWebClient().getPage(p, "configure").getFormByName("config"));

        GlobalTextareaChoiceListProvider saved = (GlobalTextareaChoiceListProvider)
                ((ExtensibleChoiceParameterDefinition) p.getProperty(ParametersDefinitionProperty.class)
                                .getParameterDefinition("SHARED"))
                        .getChoiceListProvider();
        assertTrue(saved.isAddEditedValue());
        assertEquals(WhenToAdd.CompletedStable, saved.getWhenToAdd());
        assertTrue(saved.isAddToTop());
        j.assertEqualDataBoundBeans(provider, saved);
    }

    @Test
    void textareaAddToTopInsertsAtPositionZeroAndUpdatesDefault() throws Exception {
        FreeStyleProject p = j.createFreeStyleProject("textarea-add-to-top");
        TextareaChoiceListProvider provider = new TextareaChoiceListProvider("v1\nv2", null, true, WhenToAdd.Triggered);
        provider.setAddToTop(true);
        ExtensibleChoiceParameterDefinition def =
                new ExtensibleChoiceParameterDefinition("VERSION", provider, true, "Version");
        p.addProperty(new ParametersDefinitionProperty(def));

        // First new value should be inserted at position 0
        j.assertBuildStatusSuccess(
                p.scheduleBuild2(0, new ParametersAction(new StringParameterValue("VERSION", "v3"))));
        j.waitUntilNoActivity();
        assertEquals(Arrays.asList("v3", "v1", "v2"), provider.getChoiceList());
        ParameterValue defaultVal1 = def.getDefaultParameterValue();
        assertNotNull(defaultVal1);
        assertEquals("v3", defaultVal1.getValue());

        // Second new value should become the new position 0
        j.assertBuildStatusSuccess(
                p.scheduleBuild2(0, new ParametersAction(new StringParameterValue("VERSION", "v4"))));
        j.waitUntilNoActivity();
        assertEquals(Arrays.asList("v4", "v3", "v1", "v2"), provider.getChoiceList());
        ParameterValue defaultVal2 = def.getDefaultParameterValue();
        assertNotNull(defaultVal2);
        assertEquals("v4", defaultVal2.getValue());

        // Existing value should NOT be duplicated or moved
        j.assertBuildStatusSuccess(
                p.scheduleBuild2(0, new ParametersAction(new StringParameterValue("VERSION", "v2"))));
        j.waitUntilNoActivity();
        assertEquals(Arrays.asList("v4", "v3", "v1", "v2"), provider.getChoiceList());
    }

    @Test
    void textareaDefaultAddToTopFalseStillAppendsToBottom() throws Exception {
        FreeStyleProject p = j.createFreeStyleProject("textarea-append-default");
        TextareaChoiceListProvider provider = new TextareaChoiceListProvider("v1\nv2", null, true, WhenToAdd.Completed);
        assertFalse(provider.isAddToTop());
        p.addProperty(new ParametersDefinitionProperty(
                new ExtensibleChoiceParameterDefinition("VERSION", provider, true, "Version")));

        j.assertBuildStatusSuccess(
                p.scheduleBuild2(0, new ParametersAction(new StringParameterValue("VERSION", "v3"))));
        j.waitUntilNoActivity();
        assertEquals(Arrays.asList("v1", "v2", "v3"), provider.getChoiceList());
    }

    @Test
    void globalAddToTopInsertsAtPositionZeroAndPersists() throws Exception {
        GlobalTextareaChoiceListProvider.DescriptorImpl descriptor = getGlobalDescriptor();
        descriptor.setChoiceListEntryList(
                Collections.singletonList(new GlobalTextareaChoiceListEntry("envs", "dev\nstaging", true)));
        descriptor.save();

        FreeStyleProject p = j.createFreeStyleProject("global-add-to-top");
        GlobalTextareaChoiceListProvider provider =
                new GlobalTextareaChoiceListProvider("envs", null, true, WhenToAdd.CompletedStable);
        provider.setAddToTop(true);
        ExtensibleChoiceParameterDefinition def = new ExtensibleChoiceParameterDefinition("ENV", provider, true, "Env");
        p.addProperty(new ParametersDefinitionProperty(def));

        j.assertBuildStatusSuccess(p.scheduleBuild2(0, new ParametersAction(new StringParameterValue("ENV", "prod"))));
        j.waitUntilNoActivity();

        descriptor.load();
        assertEquals(Arrays.asList("prod", "dev", "staging"), descriptor.getChoiceList("envs"));
        ParameterValue defaultVal = def.getDefaultParameterValue();
        assertNotNull(defaultVal);
        assertEquals("prod", defaultVal.getValue());
    }

    @Test
    void pipelineAddToTopWorksForTextareaAndGlobalProviders() throws Exception {
        GlobalTextareaChoiceListProvider.DescriptorImpl descriptor = getGlobalDescriptor();
        descriptor.setChoiceListEntryList(
                Collections.singletonList(new GlobalTextareaChoiceListEntry("pipe_tags", "t1\nt2", true)));
        descriptor.save();

        WorkflowJob job = j.createProject(WorkflowJob.class, "pipeline-add-to-top");
        TextareaChoiceListProvider textareaProvider =
                new TextareaChoiceListProvider("a\nb", null, true, WhenToAdd.Completed);
        textareaProvider.setAddToTop(true);

        GlobalTextareaChoiceListProvider globalProvider =
                new GlobalTextareaChoiceListProvider("pipe_tags", null, true, WhenToAdd.Triggered);
        globalProvider.setAddToTop(true);

        job.addProperty(new ParametersDefinitionProperty(
                new ExtensibleChoiceParameterDefinition("LOCAL", textareaProvider, true, "Local"),
                new ExtensibleChoiceParameterDefinition("GLOBAL", globalProvider, true, "Global")));
        job.setDefinition(new PipelineAddEditedValueTest.StubFlowDefinition(false));

        j.assertBuildStatusSuccess(job.scheduleBuild2(
                0,
                new ParametersAction(
                        new StringParameterValue("LOCAL", "z-first"), new StringParameterValue("GLOBAL", "t3"))));
        j.waitUntilNoActivity();

        assertEquals(Arrays.asList("z-first", "a", "b"), textareaProvider.getChoiceList());
        descriptor.load();
        assertEquals(Arrays.asList("t3", "t1", "t2"), descriptor.getChoiceList("pipe_tags"));
    }
}
