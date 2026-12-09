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

import edu.umd.cs.findbugs.annotations.NonNull;
import hudson.EnvVars;
import hudson.Extension;
import hudson.Util;
import hudson.model.EnvironmentContributor;
import hudson.model.Job;
import hudson.model.ParameterDefinition;
import hudson.model.ParametersAction;
import hudson.model.ParametersDefinitionProperty;
import hudson.model.Run;
import hudson.model.StringParameterValue;
import hudson.model.TaskListener;
import java.io.IOException;

/**
 * Contributes provider-specific environment variables for {@link ExtensibleChoiceParameterDefinition} parameters
 * to Freestyle and Pipeline builds.
 */
@Extension
public class ChoiceEnvironmentContributor extends EnvironmentContributor {

    @Override
    @SuppressWarnings("rawtypes")
    public void buildEnvironmentFor(@NonNull Run r, @NonNull EnvVars envs, @NonNull TaskListener listener)
            throws IOException, InterruptedException {
        Job<?, ?> job = r.getParent();
        ParametersDefinitionProperty pp = job.getProperty(ParametersDefinitionProperty.class);
        if (pp == null) {
            return;
        }

        ParametersAction action = r.getAction(ParametersAction.class);
        if (action == null) {
            return;
        }

        for (StringParameterValue value : Util.filter(action.getParameters(), StringParameterValue.class)) {
            ParameterDefinition def = pp.getParameterDefinition(value.getName());
            if (!(def instanceof ExtensibleChoiceParameterDefinition)) {
                continue;
            }
            ExtensibleChoiceParameterDefinition choiceDef = (ExtensibleChoiceParameterDefinition) def;
            ChoiceListProvider provider = choiceDef.getEnabledChoiceListProvider();
            if (provider != null) {
                Object rawValue = value.getValue();
                provider.buildEnvironment(r, choiceDef, rawValue != null ? rawValue.toString() : null, envs);
            }
        }
    }
}
