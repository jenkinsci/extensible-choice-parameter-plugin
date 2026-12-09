/*
 * The MIT License
 *
 * Copyright (c) 2012-2013 IKEDA Yasuyuki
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

import hudson.DescriptorExtensionList;
import hudson.EnvVars;
import hudson.ExtensionPoint;
import hudson.model.AbstractBuild;
import hudson.model.AbstractDescribableImpl;
import hudson.model.AbstractProject;
import hudson.model.Descriptor;
import hudson.model.Hudson;
import hudson.model.Job;
import hudson.model.Run;
import java.io.Serializable;
import java.util.List;

/**
 * The abstract base class of modules provides choices.
 *
 * Create a new choice provider in following steps:
 * <ol>
 *    <li>Define a new class derived from ChoiceListProvider</li>
 *    <li>Override getChoiceList(), which returns the choices.</li>
 *    <li>Define the internal public static class named DescriptorImpl, derived from Descriptor&lt;ChoiceListProvider&gt;</li>
 *    <li>annotate the DescriptorImpl with Extension</li>
 * </ol>
 */
public abstract class ChoiceListProvider extends AbstractDescribableImpl<ChoiceListProvider>
        implements ExtensionPoint, Serializable {
    private static final long serialVersionUID = 8965389708210167871L;

    /**
     * Returns the choices.
     *
     * @return the choices list.
     */
    public abstract List<String> getChoiceList();

    /**
     * Returns the default choice value.
     *
     * null indicates the first one is the default value.
     *
     * @return the default choice value.
     */
    public String getDefaultChoice() {
        return null;
    }

    /**
     * Called when a build is triggered
     *
     * Implementations can override this method, and do custom behavior.
     * Default implementation do nothing at all.
     *
     * @param job the job with which this choice provider is used.
     * @param def the parameter definition the value specified
     * @param value the value specified.
     */
    public void onBuildTriggeredWithValue(
            AbstractProject<?, ?> job, ExtensibleChoiceParameterDefinition def, String value) {
        // Nothing to do.
    }

    /**
     * Called when a build is triggered for any {@link Job} (including Pipeline jobs).
     *
     * Implementations can override this method to support non-{@link AbstractProject} job types.
     * By default, delegates to {@link #onBuildTriggeredWithValue(AbstractProject, ExtensibleChoiceParameterDefinition, String)}
     * when {@code job} is an {@link AbstractProject}.
     *
     * @param job the job with which this choice provider is used.
     * @param def the parameter definition the value specified
     * @param value the value specified.
     */
    public void onBuildTriggeredWithValue(Job<?, ?> job, ExtensibleChoiceParameterDefinition def, String value) {
        if (job instanceof AbstractProject<?, ?>) {
            onBuildTriggeredWithValue((AbstractProject<?, ?>) job, def, value);
        }
    }

    /**
     * Called when a build is completed
     *
     * Implementations can override this method, and do custom behavior.
     * Default implementation do nothing at all.
     *
     * @param build the build with which this choice provider is used.
     * @param def the parameter definition the value specified
     * @param value the value specified.
     */
    public void onBuildCompletedWithValue(
            AbstractBuild<?, ?> build, ExtensibleChoiceParameterDefinition def, String value) {
        // Nothing to do.
    }

    /**
     * Called when a build is completed for any {@link Run} (including Pipeline runs).
     *
     * Implementations can override this method to support non-{@link AbstractBuild} run types.
     * By default, delegates to {@link #onBuildCompletedWithValue(AbstractBuild, ExtensibleChoiceParameterDefinition, String)}
     * when {@code build} is an {@link AbstractBuild}.
     *
     * @param build the run with which this choice provider is used.
     * @param def the parameter definition the value specified
     * @param value the value specified.
     */
    public void onBuildCompletedWithValue(Run<?, ?> build, ExtensibleChoiceParameterDefinition def, String value) {
        if (build instanceof AbstractBuild<?, ?>) {
            onBuildCompletedWithValue((AbstractBuild<?, ?>) build, def, value);
        }
    }

    /**
     * Contributes additional environment variables for a build using this choice provider.
     *
     * Implementations can override this method to expose provider-specific metadata to builds.
     * Default implementation does nothing.
     *
     * @param build the build with which this choice provider is used.
     * @param def the parameter definition using this provider.
     * @param value the parameter value selected for the build, or {@code null} if unset.
     * @param env the build environment variables map to populate.
     */
    public void buildEnvironment(Run<?, ?> build, ExtensibleChoiceParameterDefinition def, String value, EnvVars env) {
        // Nothing to do.
    }

    /**
     * Checks if access {@link #getChoiceList()} from REST API needs the {@link hudson.model.Item#BUILD} permission.
     * If true this will currently return the choices only for Job based API calls.
     *
     * @return true if allow access to choices only if BUILD permission was granted. false otherwise.
     * @since 1.8.0
     */
    public boolean requiresBuildPermission() {
        return true;
    }

    /**
     * Returns all the ChoiceListProvider subclass whose DescriptorImpl is annotated with Extension.
     * @return DescriptorExtensionList of ChoiceListProvider subclasses.
     */
    public static DescriptorExtensionList<ChoiceListProvider, Descriptor<ChoiceListProvider>> all() {
        return Hudson.getInstance()
                .<ChoiceListProvider, Descriptor<ChoiceListProvider>>getDescriptorList(ChoiceListProvider.class);
    }
}
