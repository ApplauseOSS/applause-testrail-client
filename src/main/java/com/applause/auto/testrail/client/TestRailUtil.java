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

import com.applause.auto.testrail.client.enums.TestResultStatus;
import com.applause.auto.testrail.client.models.config.TestRailDto;
import com.applause.auto.testrail.client.models.testrail.StatusDto;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.regex.Pattern;
import javax.annotation.Nullable;
import lombok.NonNull;
import lombok.experimental.UtilityClass;
import lombok.extern.slf4j.Slf4j;
import org.apache.commons.lang3.StringUtils;

/** A Utility class for interacting with TestRail */
@UtilityClass
@Slf4j
public class TestRailUtil {
  // TestRail default statuses. see http://docs.gurock.com/testrail-api2/reference-statuses
  /** The TestRail passed status */
  public static final int TESTRAIL_PASSED_STATUS_ID = 1;

  /** The TestRail blocked status */
  public static final int TESTRAIL_BLOCKED_STATUS_ID = 2;

  /** The TestRail untested status */
  public static final int TESTRAIL_UNTESTED_STATUS_ID = 3;

  /** The TestRail retest status */
  public static final int TESTRAIL_RETEST_STATUS_ID = 4;

  /** The TestRail failed status */
  public static final int TESTRAIL_FAILED_STATUS_ID = 5;

  /** A default status mapping */
  public static final Map<TestResultStatus, Integer> DEFAULT_STATUS_MAPPING;

  static {
    DEFAULT_STATUS_MAPPING = new HashMap<>();
    DEFAULT_STATUS_MAPPING.put(TestResultStatus.PASSED, TESTRAIL_PASSED_STATUS_ID);
    DEFAULT_STATUS_MAPPING.put(TestResultStatus.FAILED, TESTRAIL_FAILED_STATUS_ID);
    DEFAULT_STATUS_MAPPING.put(TestResultStatus.SKIPPED, TESTRAIL_BLOCKED_STATUS_ID);
    DEFAULT_STATUS_MAPPING.put(TestResultStatus.CANCELED, TESTRAIL_BLOCKED_STATUS_ID);
    DEFAULT_STATUS_MAPPING.put(TestResultStatus.ERROR, TESTRAIL_BLOCKED_STATUS_ID);
  }

  /**
   * Helps to extract out the TestRail test case id from a String
   *
   * @param testCaseId The test case id string
   * @return The parsed test case id
   */
  public static long extractTestCaseId(@NonNull final String testCaseId) {
    return Long.parseLong(testCaseId.replace("C", ""));
  }

  /**
   * Checks to make sure the test rails case id passed in is of a valid format
   *
   * @param testCaseId string to check
   * @return true if valid (or blank/null), false if not
   */
  public static boolean validateTestRailCaseId(final String testCaseId) {
    if (StringUtils.isBlank(testCaseId)) {
      return false;
    }
    // It's valid if it's a number or a number preceded by the character 'C'
    return Pattern.matches("C?\\d+", testCaseId);
  }

  /**
   * Returns the customer's custom TestRail status mappings
   *
   * @param testRailDto company's TestRail account
   * @return map from Applause TestResultStatus -> TestRail Test Result Status numeric ID
   */
  public static Map<TestResultStatus, Integer> buildCustomStatusMapping(
      @NonNull final TestRailDto testRailDto) {
    var mapping = new HashMap<TestResultStatus, Integer>();
    mapping.put(
        TestResultStatus.PASSED,
        Optional.ofNullable(testRailDto.getMappedStatusPassed())
            .orElse(getDefaultStatus(TestResultStatus.PASSED)));
    mapping.put(
        TestResultStatus.FAILED,
        Optional.ofNullable(testRailDto.getMappedStatusFailed())
            .orElse(getDefaultStatus(TestResultStatus.FAILED)));
    mapping.put(
        TestResultStatus.SKIPPED,
        Optional.ofNullable(testRailDto.getMappedStatusSkipped())
            .orElse(getDefaultStatus(TestResultStatus.SKIPPED)));
    mapping.put(
        TestResultStatus.ERROR,
        Optional.ofNullable(testRailDto.getMappedStatusError())
            .orElse(getDefaultStatus(TestResultStatus.ERROR)));
    mapping.put(
        TestResultStatus.CANCELED,
        Optional.ofNullable(testRailDto.getMappedStatusCanceled())
            .orElse(getDefaultStatus(TestResultStatus.CANCELED)));
    return mapping;
  }

  /**
   * Maps the Applause Test Result Status to TestRail status id. 1 = Passed 2 = Blocked 3 = Untested
   * (not allowed when adding a result) 4 = Retest 5 = Failed ...plus optional custom per-company
   * statuses. See "status_id" under Request Fields <a
   * href="http://docs.gurock.com/testrail-api2/reference-results#add_result">here</a>
   *
   * @param status our status enum
   * @param statusMapping optional custom applause -> TestRail result status mapping
   * @return appropriate TestRail ID enum
   */
  public static int getStatus(
      @NonNull final TestResultStatus status, final Map<TestResultStatus, Integer> statusMapping) {
    if (null == statusMapping) {
      log.warn("no custom status map passed in, going with default");
      return getDefaultStatus(status);
    }
    var customTestRailStatus = statusMapping.get(status);
    if (null == customTestRailStatus) {
      var defaultStatus = getDefaultStatus(status);
      log.warn("no value found for {} in the mapping, using default {}", status, defaultStatus);
      return defaultStatus;
    } else {
      log.debug(
          "return custom TestRail status id {} for {}", customTestRailStatus, status.getValue());
      return customTestRailStatus;
    }
  }

  /**
   * Builds a case-insensitive lookup from TestRail status name to status id, for statuses a failed
   * result may be reported with instead of its normal mapping. Each status is reachable by both its
   * system name (e.g. custom_status1) and its label (e.g. Known Issue). If two statuses share a
   * key, the first one wins and a warning is logged.
   *
   * <p>Two kinds of status are left out, so requesting one falls back to the normal mapping:
   *
   * <ul>
   *   <li>Untested, which TestRail doesn't allow when adding a result. Sending it makes TestRail
   *       reject the whole batch of results.
   *   <li>Passed, so a failing test can't be reported as passed by mistake.
   * </ul>
   *
   * @param statuses the statuses returned by TestRail's get_statuses
   * @return map from normalized name or label to TestRail status id
   */
  public static Map<String, Integer> buildStatusLookup(@NonNull final List<StatusDto> statuses) {
    final var lookup = new HashMap<String, Integer>();
    for (final StatusDto status : statuses) {
      if (!canReportFailureAs(status)) {
        continue;
      }
      for (final String key : List.of(status.getName(), status.getLabel())) {
        final var normalized = normalizeStatusName(key);
        final var existing = lookup.putIfAbsent(normalized, status.getId());
        if (existing != null && !existing.equals(status.getId())) {
          log.warn(
              "TestRail status [{}] matches both status id {} and {}, using {}",
              key,
              existing,
              status.getId(),
              existing);
        }
      }
    }
    return lookup;
  }

  /**
   * Resolves a TestRail status name or label to its status id
   *
   * @param lookup the lookup from {@link #buildStatusLookup(List)}
   * @param nameOrLabel the status system name or label. Case and surrounding whitespace are ignored
   * @return the status id, or empty if the input is blank or no status matches
   */
  public static Optional<Integer> resolveStatusId(
      @NonNull final Map<String, Integer> lookup, @Nullable final String nameOrLabel) {
    if (StringUtils.isBlank(nameOrLabel)) {
      return Optional.empty();
    }
    return Optional.ofNullable(lookup.get(normalizeStatusName(nameOrLabel)));
  }

  private static boolean canReportFailureAs(final StatusDto status) {
    final boolean untested =
        Boolean.TRUE.equals(status.getIsUntested())
            || status.getId() == TESTRAIL_UNTESTED_STATUS_ID;
    return !untested && status.getId() != TESTRAIL_PASSED_STATUS_ID;
  }

  private static String normalizeStatusName(final String name) {
    return name.toLowerCase(Locale.ROOT).trim();
  }

  /**
   * Returns the "default" mapped Applause -> TestRail test status
   *
   * @param status our status enum
   * @return appropriate TestRail ID enum
   */
  public static int getDefaultStatus(@NonNull final TestResultStatus status) {
    var defaultStatus = TestRailUtil.DEFAULT_STATUS_MAPPING.get(status);
    if (null == defaultStatus) {
      throw new IllegalArgumentException("Status " + status + " does not have a default");
    } else {
      return defaultStatus;
    }
  }

  /**
   * Cleans Plan Name passed in from Jenkins into a TestRail friendly looking name.
   *
   * @param originalPlanName the original plan name passed in from Jenkins
   * @return The cleaned testrail plan name
   */
  public static String cleanTestRailPlanName(final String originalPlanName) {
    // strip UTC from build timestamp that gets passed into the plan name
    String planName = originalPlanName.replace(" UTC", "");

    // replace underscores - only used for jenkins and reads better without
    planName = planName.replace("_", " - ");

    return planName;
  }
}
