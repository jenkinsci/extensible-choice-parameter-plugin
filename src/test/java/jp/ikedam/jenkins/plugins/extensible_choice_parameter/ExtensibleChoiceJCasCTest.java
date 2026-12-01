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

import io.jenkins.plugins.casc.ConfigurationAsCode;
import java.io.ByteArrayOutputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Arrays;
import java.util.Collections;
import jenkins.model.Jenkins;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.jvnet.hudson.test.JenkinsRule;
import org.jvnet.hudson.test.junit.jupiter.WithJenkins;

/**
 * Verifies Jenkins Configuration as Code (JCasC) import and export for extensible-choice-parameter.
 */
@WithJenkins
class ExtensibleChoiceJCasCTest {

    private JenkinsRule j;

    @BeforeEach
    void setUp(JenkinsRule rule) {
        j = rule;
    }

    @Test
    void configureAndExportWithJCasC(@TempDir Path tempDir) throws Exception {
        String yaml = String.join(
                "\n",
                "unclassified:",
                "  extensibleChoiceParameter:",
                "    choiceListEntryList:",
                "      - name: environments",
                "        choiceListText: |",
                "          dev",
                "          staging",
                "          prod",
                "        allowAddEditedValue: true",
                "      - name: regions",
                "        choiceListText: |",
                "          us-east",
                "          eu-west",
                "        allowAddEditedValue: false");

        Path cascFile = tempDir.resolve("jenkins.yaml");
        Files.writeString(cascFile, yaml, StandardCharsets.UTF_8);

        ConfigurationAsCode.get().configure(cascFile.toUri().toString());

        GlobalTextareaChoiceListProvider.DescriptorImpl globalDescriptor =
                Jenkins.get().getDescriptorByType(GlobalTextareaChoiceListProvider.DescriptorImpl.class);

        // Verify persisted global choice list entries
        globalDescriptor.load();
        assertEquals(2, globalDescriptor.getChoiceListEntryList().size());

        GlobalTextareaChoiceListEntry envs = globalDescriptor.getChoiceListEntry("environments");
        assertNotNull(envs);
        assertEquals(Arrays.asList("dev", "staging", "prod"), envs.getChoiceList());
        assertTrue(envs.isAllowAddEditedValue());

        GlobalTextareaChoiceListEntry regions = globalDescriptor.getChoiceListEntry("regions");
        assertNotNull(regions);
        assertEquals(Arrays.asList("us-east", "eu-west"), regions.getChoiceList());
        assertFalse(regions.isAllowAddEditedValue());

        // Verify JCasC export contains extensibleChoiceParameter configuration
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        ConfigurationAsCode.get().export(out);
        String exportedYaml = out.toString(StandardCharsets.UTF_8);
        assertTrue(exportedYaml.contains("extensibleChoiceParameter:"), "Exported YAML should contain symbol");
        assertTrue(exportedYaml.contains("choiceListEntryList:"), "Exported YAML should contain choiceListEntryList");
        assertTrue(exportedYaml.contains("environments"), "Exported YAML should contain environments entry");
        assertTrue(exportedYaml.contains("regions"), "Exported YAML should contain regions entry");

        // Verify round-trip: clear state, re-apply exported YAML, and assert values are restored
        globalDescriptor.setChoiceListEntryList(Collections.emptyList());
        globalDescriptor.save();
        assertTrue(globalDescriptor.getChoiceListEntryList().isEmpty());

        Path exportedFile = tempDir.resolve("exported.yaml");
        Files.writeString(exportedFile, exportedYaml, StandardCharsets.UTF_8);
        ConfigurationAsCode.get().configure(exportedFile.toUri().toString());

        assertEquals(Arrays.asList("dev", "staging", "prod"), globalDescriptor.getChoiceList("environments"));
        assertEquals(Arrays.asList("us-east", "eu-west"), globalDescriptor.getChoiceList("regions"));
        assertTrue(globalDescriptor.getChoiceListEntry("environments").isAllowAddEditedValue());
        assertFalse(globalDescriptor.getChoiceListEntry("regions").isAllowAddEditedValue());
    }
}
