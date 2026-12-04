/*
*
* Copyright © 2026 Applause App Quality, Inc.
*
* Licensed under the Apache License, Version 2.0 (the "License");
* you may not use this file except in compliance with the License.
* You may obtain a copy of the License at
*
*      http://www.apache.org/licenses/LICENSE-2.0
*
* Unless required by applicable law or agreed to in writing, software
* distributed under the License is distributed on an "AS IS" BASIS,
* WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied.
* See the License for the specific language governing permissions and
* limitations under the License.
*
*/
package com.applause.auto.testrail.client;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.applause.auto.testrail.client.TestRailResultUploader.UploadResultDto;
import com.applause.auto.testrail.client.enums.TestResultStatus;
import java.util.Map;
import org.junit.jupiter.api.Test;

public class TestRailResultUploaderTest {
  private static final int FAILED_ID = 5;
  private static final int BLOCKED_ID = 2;
  private static final int PASSED_ID = 1;
  private static final int KNOWN_ISSUE_ID = 7;
  private static final Map<String, Integer> LOOKUP =
      Map.of("known issue", KNOWN_ISSUE_ID, "custom_status1", KNOWN_ISSUE_ID);

  @Test
  public void failedWithKnownOverrideUsesOverrideStatusAndDefects() {
    final var result =
        new UploadResultDto(
            "C1", TestResultStatus.FAILED, "comment", "Known Issue", "ANDROID-8215");

    final var statusComment = TestRailResultUploader.toStatusComment(result, FAILED_ID, LOOKUP);

    assertEquals(KNOWN_ISSUE_ID, statusComment.statusId());
    assertEquals("comment", statusComment.comment());
    assertEquals("ANDROID-8215", statusComment.defects());
  }

  @Test
  public void failedWithOverrideMatchesBySystemName() {
    final var result =
        new UploadResultDto("C1", TestResultStatus.FAILED, "comment", "custom_status1", null);

    final var statusComment = TestRailResultUploader.toStatusComment(result, FAILED_ID, LOOKUP);

    assertEquals(KNOWN_ISSUE_ID, statusComment.statusId());
    assertNull(statusComment.defects());
  }

  @Test
  public void failedWithUnknownOverrideFallsBackToMappedStatusWithWarningAndKeepsDefects() {
    final var result =
        new UploadResultDto("C1", TestResultStatus.FAILED, "comment", "Does Not Exist", "X-1");

    final var statusComment = TestRailResultUploader.toStatusComment(result, FAILED_ID, LOOKUP);

    assertEquals(FAILED_ID, statusComment.statusId());
    assertEquals("X-1", statusComment.defects());
    assertTrue(statusComment.comment().startsWith("comment"), "original comment is preserved");
    assertTrue(
        statusComment.comment().contains("Requested TestRail status \"Does Not Exist\" not found"),
        "comment should explain the fallback");
  }

  @Test
  public void failedWithoutOverrideUsesMappedStatus() {
    final var result = new UploadResultDto("C1", TestResultStatus.FAILED, "comment");

    final var statusComment = TestRailResultUploader.toStatusComment(result, FAILED_ID, LOOKUP);

    assertEquals(FAILED_ID, statusComment.statusId());
    assertEquals("comment", statusComment.comment());
    assertNull(statusComment.defects());
  }

  @Test
  public void blankOverrideIsTreatedAsNoOverride() {
    final var result = new UploadResultDto("C1", TestResultStatus.FAILED, "comment", "  ", null);

    final var statusComment = TestRailResultUploader.toStatusComment(result, FAILED_ID, LOOKUP);

    assertEquals(FAILED_ID, statusComment.statusId());
    assertEquals("comment", statusComment.comment());
  }

  @Test
  public void blankDefectsAreNotSent() {
    final var blank =
        new UploadResultDto("C1", TestResultStatus.FAILED, "comment", "Known Issue", "   ");
    final var none = new UploadResultDto("C2", TestResultStatus.PASSED, "comment", null, "");

    assertNull(TestRailResultUploader.toStatusComment(blank, FAILED_ID, LOOKUP).defects());
    assertNull(TestRailResultUploader.toStatusComment(none, PASSED_ID, LOOKUP).defects());
  }

  @Test
  public void defectsAreTrimmed() {
    final var result =
        new UploadResultDto(
            "C1", TestResultStatus.FAILED, "comment", "Known Issue", "  ANDROID-8215, IOS-1 ");

    assertEquals(
        "ANDROID-8215, IOS-1",
        TestRailResultUploader.toStatusComment(result, FAILED_ID, LOOKUP).defects());
  }

  @Test
  public void overrideIsIgnoredForPassedAndSkippedResults() {
    final var passed =
        new UploadResultDto("C1", TestResultStatus.PASSED, "comment", "Known Issue", null);
    final var skipped =
        new UploadResultDto("C2", TestResultStatus.SKIPPED, "comment", "Known Issue", null);

    assertEquals(
        PASSED_ID, TestRailResultUploader.toStatusComment(passed, PASSED_ID, LOOKUP).statusId());
    assertEquals(
        BLOCKED_ID, TestRailResultUploader.toStatusComment(skipped, BLOCKED_ID, LOOKUP).statusId());
    assertEquals(
        "comment", TestRailResultUploader.toStatusComment(passed, PASSED_ID, LOOKUP).comment());
  }
}
