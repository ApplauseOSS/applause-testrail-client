/*
*
* Copyright © 2023-2026 Applause App Quality, Inc.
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
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.applause.auto.testrail.client.enums.TestResultStatus;
import com.applause.auto.testrail.client.models.config.TestRailDto;
import com.applause.auto.testrail.client.models.testrail.StatusDto;
import java.util.List;
import java.util.Optional;
import org.junit.jupiter.api.Test;

public class TestRailUtilTest {

  @Test
  public void testValidateTestRailCaseIdNull() {
    assertFalse(TestRailUtil.validateTestRailCaseId(null), "should never allow a null value");
  }

  @Test
  public void testValidateTestRailCaseIdBlank() {
    assertFalse(TestRailUtil.validateTestRailCaseId(""), "should never allow a null value");
  }

  @Test
  public void testValidateTestRailCaseIdPositive() {
    assertTrue(TestRailUtil.validateTestRailCaseId("1"), "small number should work");
    assertTrue(
        TestRailUtil.validateTestRailCaseId("1234567890987654321"), "large number should work");
    assertTrue(TestRailUtil.validateTestRailCaseId("C1"), "small number with C prefix should work");
    assertTrue(
        TestRailUtil.validateTestRailCaseId("C1234567890987654321"),
        "big number with C prefix should work");
  }

  @Test
  public void testValidateTestRailCaseIdNegative() {
    assertFalse(
        TestRailUtil.validateTestRailCaseId("abc"), "non-number characters should not work");
    assertFalse(TestRailUtil.validateTestRailCaseId("123.456"), "floats should not work");
    assertFalse(TestRailUtil.validateTestRailCaseId("-17643"), "negative numbers should not work");

    assertFalse(TestRailUtil.validateTestRailCaseId("`"), "non-number character should not work");
    assertFalse(TestRailUtil.validateTestRailCaseId("FTX-680"), "JIRA callouts should not work");
    assertFalse(TestRailUtil.validateTestRailCaseId("[null]"), "fake null values should not work");
  }

  @Test
  public void testBuildCustomStatusMap() {
    final var statusPassed = 931;
    final var statusFailed = 446;
    final var statusSkipped = 1112;
    final var statusError = 12421;
    final var statusCanceled = 8465;

    final var testRailDto =
        new TestRailDto()
            .setMappedStatusPassed(statusPassed)
            .setMappedStatusFailed(statusFailed)
            .setMappedStatusSkipped(statusSkipped)
            .setMappedStatusError(statusError)
            .setMappedStatusCanceled(statusCanceled);

    final var returnedMap = TestRailUtil.buildCustomStatusMapping(testRailDto);

    assertEquals(
        statusPassed,
        returnedMap.get(TestResultStatus.PASSED).intValue(),
        "should have right property");
    assertEquals(
        statusFailed,
        returnedMap.get(TestResultStatus.FAILED).intValue(),
        "should have right property");
    assertEquals(
        statusSkipped,
        returnedMap.get(TestResultStatus.SKIPPED).intValue(),
        "should have right property");
    assertEquals(
        statusError,
        returnedMap.get(TestResultStatus.ERROR).intValue(),
        "should have right property");
    assertEquals(
        statusCanceled,
        returnedMap.get(TestResultStatus.CANCELED).intValue(),
        "should have right property");
  }

  private static StatusDto status(final int id, final String name, final String label) {
    return StatusDto.builder().id(id).name(name).label(label).build();
  }

  private static final List<StatusDto> STATUSES =
      List.of(
          status(1, "passed", "Passed"),
          status(5, "failed", "Failed"),
          status(7, "custom_status1", "Known Issue"),
          status(8, "custom_status2", "AU Issue"));

  @Test
  public void testResolveStatusIdByName() {
    final var lookup = TestRailUtil.buildStatusLookup(STATUSES);
    assertEquals(Optional.of(7), TestRailUtil.resolveStatusId(lookup, "custom_status1"));
  }

  @Test
  public void testResolveStatusIdByLabel() {
    final var lookup = TestRailUtil.buildStatusLookup(STATUSES);
    assertEquals(Optional.of(8), TestRailUtil.resolveStatusId(lookup, "AU Issue"));
  }

  @Test
  public void testResolveStatusIdIgnoresCaseAndWhitespace() {
    final var lookup = TestRailUtil.buildStatusLookup(STATUSES);
    assertEquals(Optional.of(7), TestRailUtil.resolveStatusId(lookup, "  known ISSUE "));
    assertEquals(Optional.of(7), TestRailUtil.resolveStatusId(lookup, "CUSTOM_STATUS1"));
  }

  @Test
  public void testResolveStatusIdNotFound() {
    final var lookup = TestRailUtil.buildStatusLookup(STATUSES);
    assertEquals(Optional.empty(), TestRailUtil.resolveStatusId(lookup, "Does Not Exist"));
  }

  @Test
  public void testResolveStatusIdBlankOrNull() {
    final var lookup = TestRailUtil.buildStatusLookup(STATUSES);
    assertEquals(Optional.empty(), TestRailUtil.resolveStatusId(lookup, null));
    assertEquals(Optional.empty(), TestRailUtil.resolveStatusId(lookup, ""));
    assertEquals(Optional.empty(), TestRailUtil.resolveStatusId(lookup, "   "));
  }

  @Test
  public void testLookupExcludesUntestedByFlag() {
    final var lookup =
        TestRailUtil.buildStatusLookup(
            List.of(
                StatusDto.builder()
                    .id(3)
                    .name("untested")
                    .label("Untested")
                    .isUntested(true)
                    .build()));
    assertEquals(Optional.empty(), TestRailUtil.resolveStatusId(lookup, "Untested"));
    assertEquals(Optional.empty(), TestRailUtil.resolveStatusId(lookup, "untested"));
  }

  @Test
  public void testLookupExcludesUntestedByIdEvenWithoutFlag() {
    // TestRail's built-in Untested status has id 3, even if the is_untested flag is missing
    final var lookup = TestRailUtil.buildStatusLookup(List.of(status(3, "untested", "Untested")));
    assertEquals(Optional.empty(), TestRailUtil.resolveStatusId(lookup, "Untested"));
  }

  @Test
  public void testLookupExcludesPassed() {
    final var lookup = TestRailUtil.buildStatusLookup(STATUSES);
    assertEquals(Optional.empty(), TestRailUtil.resolveStatusId(lookup, "Passed"));
    assertEquals(Optional.empty(), TestRailUtil.resolveStatusId(lookup, "passed"));
  }

  @Test
  public void testLookupKeepsOtherBuiltInAndCustomStatuses() {
    final var lookup =
        TestRailUtil.buildStatusLookup(
            List.of(
                status(1, "passed", "Passed"),
                status(2, "blocked", "Blocked"),
                status(3, "untested", "Untested"),
                status(4, "retest", "Retest"),
                status(5, "failed", "Failed"),
                status(7, "custom_status1", "Known Issue")));
    assertEquals(Optional.of(2), TestRailUtil.resolveStatusId(lookup, "Blocked"));
    assertEquals(Optional.of(4), TestRailUtil.resolveStatusId(lookup, "Retest"));
    assertEquals(Optional.of(5), TestRailUtil.resolveStatusId(lookup, "Failed"));
    assertEquals(Optional.of(7), TestRailUtil.resolveStatusId(lookup, "Known Issue"));
  }

  @Test
  public void testBuildStatusLookupEmpty() {
    final var lookup = TestRailUtil.buildStatusLookup(List.of());
    assertTrue(lookup.isEmpty());
    assertEquals(Optional.empty(), TestRailUtil.resolveStatusId(lookup, "Known Issue"));
  }

  @Test
  public void testBuildStatusLookupDuplicateKeepsFirstAndDoesNotThrow() {
    final var lookup =
        TestRailUtil.buildStatusLookup(
            List.of(
                status(7, "custom_status1", "Known Issue"),
                status(9, "custom_status3", "known issue")));
    assertEquals(Optional.of(7), TestRailUtil.resolveStatusId(lookup, "Known Issue"));
    assertEquals(Optional.of(9), TestRailUtil.resolveStatusId(lookup, "custom_status3"));
  }
}
