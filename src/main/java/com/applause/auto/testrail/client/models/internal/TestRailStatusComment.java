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
package com.applause.auto.testrail.client.models.internal;

import javax.annotation.Nullable;
import lombok.NonNull;

/**
 * Named class for the TestRail status, comment and optional defects of a single result
 *
 * @param statusId The TestRail status id to report
 * @param comment The result comment
 * @param defects Optional comma-separated defect ids (e.g. Jira keys) to link to the result
 */
public record TestRailStatusComment(
    @NonNull Integer statusId, @NonNull String comment, @Nullable String defects) {

  /**
   * Creates a status and comment pair without any defects
   *
   * @param statusId The TestRail status id to report
   * @param comment The result comment
   */
  public TestRailStatusComment(@NonNull final Integer statusId, @NonNull final String comment) {
    this(statusId, comment, null);
  }
}
