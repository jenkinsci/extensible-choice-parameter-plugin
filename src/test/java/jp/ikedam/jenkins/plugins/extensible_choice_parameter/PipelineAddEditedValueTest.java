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
import static org.junit.jupiter.api.Assertions.assertTrue;

import hudson.AbortException;
import hudson.model.Action;
import hudson.model.ParametersAction;
import hudson.model.ParametersDefinitionProperty;
import hudson.model.Result;
import hudson.model.StringParameterValue;
import hudson.model.TaskListener;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;
import jenkins.model.Jenkins;
import jp.ikedam.jenkins.plugins.extensible_choice_parameter.AddEditedChoiceListProvider.WhenToAdd;
import org.jenkinsci.plugins.workflow.flow.FlowDefinition;
import org.jenkinsci.plugins.workflow.flow.FlowDefinitionDescriptor;
import org.jenkinsci.plugins.workflow.flow.FlowExecution;
import org.jenkinsci.plugins.workflow.flow.FlowExecutionOwner;
import org.jenkinsci.plugins.workflow.graph.FlowNode;
import org.jenkinsci.plugins.workflow.job.WorkflowJob;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.jvnet.hudson.test.JenkinsRule;
import org.jvnet.hudson.test.TestExtension;
import org.jvnet.hudson.test.junit.jupiter.WithJenkins;

/**
 * Verifies that adding edited parameter values works for Pipeline ({@link WorkflowJob}) builds.
 */
@WithJenkins
class PipelineAddEditedValueTest {

    private JenkinsRule j;

    @BeforeEach
    void setUp(JenkinsRule rule) {
        j = rule;
    }

    private GlobalTextareaChoiceListProvider.DescriptorImpl getGlobalDescriptor() {
        return (GlobalTextareaChoiceListProvider.DescriptorImpl)
                Jenkins.get().getDescriptorOrDie(GlobalTextareaChoiceListProvider.class);
    }

    public static class StubFlowDefinition extends FlowDefinition {
        private final boolean fail;

        public StubFlowDefinition(boolean fail) {
            this.fail = fail;
        }

        @Override
        public FlowExecution create(FlowExecutionOwner handle, TaskListener listener, List<? extends Action> actions)
                throws Exception {
            if (fail) {
                throw new AbortException("Simulated pipeline failure");
            }
            return new CompletedFlowExecution(handle);
        }

        @TestExtension
        public static class DescriptorImpl extends FlowDefinitionDescriptor {
            @Override
            public String getDisplayName() {
                return "Stub Flow";
            }
        }
    }

    private static class CompletedFlowExecution extends FlowExecution {
        private final FlowExecutionOwner owner;
        private final List<org.jenkinsci.plugins.workflow.flow.GraphListener> listeners =
                new java.util.concurrent.CopyOnWriteArrayList<>();
        private FlowNode head;

        CompletedFlowExecution(FlowExecutionOwner owner) {
            this.owner = owner;
        }

        @Override
        public void start() {
            org.jenkinsci.plugins.workflow.graph.FlowStartNode startNode =
                    new org.jenkinsci.plugins.workflow.graph.FlowStartNode(this, "1");
            head = startNode;
            for (org.jenkinsci.plugins.workflow.flow.GraphListener listener : listeners) {
                listener.onNewHead(startNode);
            }
            hudson.model.Computer.threadPoolForRemoting.submit(() -> {
                org.jenkinsci.plugins.workflow.graph.FlowEndNode endNode =
                        new org.jenkinsci.plugins.workflow.graph.FlowEndNode(
                                this, "2", startNode, Result.SUCCESS, startNode);
                head = endNode;
                for (org.jenkinsci.plugins.workflow.flow.GraphListener listener : listeners) {
                    listener.onNewHead(endNode);
                }
            });
        }

        @Override
        public FlowExecutionOwner getOwner() {
            return owner;
        }

        @Override
        public List<FlowNode> getCurrentHeads() {
            return head != null ? Collections.singletonList(head) : Collections.emptyList();
        }

        @Override
        public boolean isCurrentHead(FlowNode n) {
            return head != null && head.equals(n);
        }

        @Override
        public boolean isComplete() {
            return head instanceof org.jenkinsci.plugins.workflow.graph.FlowEndNode;
        }

        @Override
        public FlowNode getNode(String id) {
            return head != null && id.equals(head.getId()) ? head : null;
        }

        @Override
        public com.google.common.util.concurrent.ListenableFuture<
                        List<org.jenkinsci.plugins.workflow.steps.StepExecution>>
                getCurrentExecutions(boolean innerMostOnly) {
            return com.google.common.util.concurrent.Futures.immediateFuture(Collections.emptyList());
        }

        @Override
        public List<Action> loadActions(FlowNode node) {
            return Collections.emptyList();
        }

        @Override
        public void saveActions(FlowNode node, List<Action> actions) {
            // No-op for completed stub execution.
        }

        @Override
        public void interrupt(Result r, jenkins.model.CauseOfInterruption... causes) {
            // No-op for completed stub execution.
        }

        @Override
        public void addListener(org.jenkinsci.plugins.workflow.flow.GraphListener listener) {
            listeners.add(listener);
        }

        @Override
        public org.springframework.security.core.Authentication getAuthentication2() {
            return hudson.security.ACL.SYSTEM2;
        }
    }

    @Test
    void globalChoiceAddsEditedValueWhenTriggeredInPipeline() throws Exception {
        GlobalTextareaChoiceListProvider.DescriptorImpl descriptor = getGlobalDescriptor();
        descriptor.setChoiceListEntryList(
                Collections.singletonList(new GlobalTextareaChoiceListEntry("env_list", "dev\nstaging", true)));
        descriptor.save();

        WorkflowJob job = j.createProject(WorkflowJob.class, "pipeline-global-triggered");
        GlobalTextareaChoiceListProvider provider =
                new GlobalTextareaChoiceListProvider("env_list", null, true, WhenToAdd.Triggered);
        job.addProperty(new ParametersDefinitionProperty(
                new ExtensibleChoiceParameterDefinition("ENV", provider, true, "Target environment")));
        job.setDefinition(new StubFlowDefinition(false));

        j.assertBuildStatusSuccess(
                job.scheduleBuild2(0, new ParametersAction(new StringParameterValue("ENV", "prod"))));
        j.waitUntilNoActivity();

        descriptor.load();
        assertEquals(Arrays.asList("dev", "staging", "prod"), descriptor.getChoiceList("env_list"));
    }

    @Test
    void globalChoiceAddsEditedValueWhenCompletedStableInPipeline() throws Exception {
        GlobalTextareaChoiceListProvider.DescriptorImpl descriptor = getGlobalDescriptor();
        descriptor.setChoiceListEntryList(
                Collections.singletonList(new GlobalTextareaChoiceListEntry("release_list", "v1\nv2", true)));
        descriptor.save();

        WorkflowJob job = j.createProject(WorkflowJob.class, "pipeline-global-completed");
        GlobalTextareaChoiceListProvider provider =
                new GlobalTextareaChoiceListProvider("release_list", null, true, WhenToAdd.CompletedStable);
        job.addProperty(new ParametersDefinitionProperty(
                new ExtensibleChoiceParameterDefinition("REL", provider, true, "Release tag")));

        // Failing build should NOT add the edited value when WhenToAdd is CompletedStable
        job.setDefinition(new StubFlowDefinition(true));
        j.assertBuildStatus(
                Result.FAILURE,
                job.scheduleBuild2(0, new ParametersAction(new StringParameterValue("REL", "v3-failed"))));
        j.waitUntilNoActivity();
        assertFalse(descriptor.getChoiceList("release_list").contains("v3-failed"));

        // Successful build SHOULD add the edited value
        job.setDefinition(new StubFlowDefinition(false));
        j.assertBuildStatusSuccess(job.scheduleBuild2(0, new ParametersAction(new StringParameterValue("REL", "v3"))));
        j.waitUntilNoActivity();

        descriptor.load();
        assertEquals(Arrays.asList("v1", "v2", "v3"), descriptor.getChoiceList("release_list"));
    }

    @Test
    void globalChoiceRespectsAllowAddEditedValueFalseInPipeline() throws Exception {
        GlobalTextareaChoiceListProvider.DescriptorImpl descriptor = getGlobalDescriptor();
        descriptor.setChoiceListEntryList(
                Collections.singletonList(new GlobalTextareaChoiceListEntry("locked_list", "a\nb", false)));
        descriptor.save();

        WorkflowJob job = j.createProject(WorkflowJob.class, "pipeline-global-disallowed");
        GlobalTextareaChoiceListProvider provider =
                new GlobalTextareaChoiceListProvider("locked_list", null, true, WhenToAdd.Triggered);
        job.addProperty(new ParametersDefinitionProperty(
                new ExtensibleChoiceParameterDefinition("ITEM", provider, true, "Locked choice")));
        job.setDefinition(new StubFlowDefinition(false));

        j.assertBuildStatusSuccess(job.scheduleBuild2(0, new ParametersAction(new StringParameterValue("ITEM", "c"))));
        j.waitUntilNoActivity();

        assertEquals(Arrays.asList("a", "b"), descriptor.getChoiceList("locked_list"));
    }

    @Test
    void textareaChoiceAddsEditedValueInPipeline() throws Exception {
        WorkflowJob job = j.createProject(WorkflowJob.class, "pipeline-textarea-completed");
        TextareaChoiceListProvider provider =
                new TextareaChoiceListProvider("alpha\nbeta", null, true, WhenToAdd.Completed);
        job.addProperty(new ParametersDefinitionProperty(
                new ExtensibleChoiceParameterDefinition("CHOICE", provider, true, "Local choice")));
        job.setDefinition(new StubFlowDefinition(false));

        j.assertBuildStatusSuccess(
                job.scheduleBuild2(0, new ParametersAction(new StringParameterValue("CHOICE", "gamma"))));
        j.waitUntilNoActivity();

        assertTrue(provider.getChoiceList().contains("gamma"));
        assertEquals(Arrays.asList("alpha", "beta", "gamma"), provider.getChoiceList());
    }
}
