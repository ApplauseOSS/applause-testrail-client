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
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.applause.auto.testrail.client.models.config.TestRailConfig;
import com.applause.auto.testrail.client.models.testrail.AddTestResultForCaseDto;
import com.applause.auto.testrail.client.models.testrail.AddTestResultsForCaseDto;
import com.google.gson.JsonParser;
import java.util.concurrent.atomic.AtomicReference;
import okhttp3.MediaType;
import okhttp3.OkHttpClient;
import okhttp3.Protocol;
import okhttp3.Response;
import okhttp3.ResponseBody;
import okio.Buffer;
import org.junit.jupiter.api.Test;

/**
 * Runs real JSON through the real Retrofit, OkHttp and Gson stack built by {@link
 * TestRailClientFactory}. The other tests mock {@link TestRailApi}, so they would not notice a
 * dependency upgrade that changes how requests are serialized or responses are parsed.
 *
 * <p>The HTTP client is a stub: an interceptor on the base client sees the request first, records
 * it, and answers with canned JSON, so there is no network.
 */
public class TestRailJsonRoundTripTest {
  private static final MediaType JSON = MediaType.parse("application/json");

  private final AtomicReference<String> requestPath = new AtomicReference<>();
  private final AtomicReference<String> requestBody = new AtomicReference<>();

  private TestRailApi apiRespondingWith(final String responseJson) {
    final var stubClient =
        new OkHttpClient.Builder()
            .addInterceptor(
                chain -> {
                  final var request = chain.request();
                  requestPath.set(request.url().encodedPath());
                  if (request.body() != null) {
                    final var buffer = new Buffer();
                    request.body().writeTo(buffer);
                    requestBody.set(buffer.readUtf8());
                  }
                  return new Response.Builder()
                      .request(request)
                      .protocol(Protocol.HTTP_1_1)
                      .code(200)
                      .message("OK")
                      .body(ResponseBody.create(responseJson, JSON))
                      .build();
                })
            .build();
    final var config =
        TestRailConfig.builder()
            .email("user@example.com")
            .apiKey("key")
            .url("https://example.testrail.io/")
            .build();
    return new TestRailClientFactory(stubClient).getTestRailApi(config);
  }

  @Test
  public void addResultsForCasesSendsSnakeCaseFieldsAndDefects() {
    final var api =
        apiRespondingWith(
            "[{\"id\":501,\"test_id\":88,\"status_id\":7,\"defects\":\"ANDROID-8215\","
                + "\"comment\":\"known issue\"}]");
    final var results = new AddTestResultsForCaseDto();
    results.add(
        AddTestResultForCaseDto.builder()
            .caseId(11L)
            .statusId(7)
            .comment("known issue")
            .defects("ANDROID-8215")
            .build());
    results.add(AddTestResultForCaseDto.builder().caseId(12L).statusId(5).comment("plain").build());

    final var response = api.addResultsForCases(99L, results).join();

    assertEquals("/add_results_for_cases/99", requestPath.get());
    final var sent = JsonParser.parseString(requestBody.get()).getAsJsonObject();
    final var sentResults = sent.getAsJsonArray("results");
    assertEquals(2, sentResults.size());

    final var withDefects = sentResults.get(0).getAsJsonObject();
    assertEquals(11L, withDefects.get("case_id").getAsLong());
    assertEquals(7, withDefects.get("status_id").getAsInt());
    assertEquals("known issue", withDefects.get("comment").getAsString());
    assertEquals("ANDROID-8215", withDefects.get("defects").getAsString());

    final var withoutDefects = sentResults.get(1).getAsJsonObject();
    assertEquals(12L, withoutDefects.get("case_id").getAsLong());
    assertEquals(5, withoutDefects.get("status_id").getAsInt());
    assertFalse(
        withoutDefects.has("defects"), "a null defects field should not be sent to TestRail");

    assertTrue(response.isSuccessful());
    final var parsed = response.body().get(0);
    assertEquals(501L, parsed.getId());
    assertEquals(88L, parsed.getTestId());
    assertEquals(7, parsed.getStatusId());
    assertEquals("ANDROID-8215", parsed.getDefects());
  }

  @Test
  public void getStatusesParsesCustomAndBuiltInStatusesForTheOverrideLookup() {
    final var api =
        apiRespondingWith(
            "[{\"id\":1,\"name\":\"passed\",\"label\":\"Passed\",\"is_system\":true,"
                + "\"is_untested\":false,\"is_final\":true,\"color_bright\":12709313,"
                + "\"color_dark\":6667107,\"color_medium\":9820525},"
                + "{\"id\":3,\"name\":\"untested\",\"label\":\"Untested\",\"is_system\":true,"
                + "\"is_untested\":true,\"is_final\":false,\"color_bright\":14250867,"
                + "\"color_dark\":8421504,\"color_medium\":11513775},"
                + "{\"id\":7,\"name\":\"custom_status1\",\"label\":\"Known Issue\","
                + "\"is_system\":false,\"is_untested\":false,\"is_final\":true,"
                + "\"color_bright\":13684944,\"color_dark\":5592405,\"color_medium\":9013641}]");

    final var response = api.getStatuses().join();

    assertEquals("/get_statuses", requestPath.get());
    assertTrue(response.isSuccessful());
    final var statuses = response.body();
    assertEquals(3, statuses.size());

    final var custom = statuses.get(2);
    assertEquals(7, custom.getId());
    assertEquals("custom_status1", custom.getName());
    assertEquals("Known Issue", custom.getLabel());
    assertEquals(Boolean.FALSE, custom.getIsSystem());
    assertEquals(Boolean.FALSE, custom.getIsUntested());
    assertEquals(Boolean.TRUE, custom.getIsFinal());
    assertEquals(13684944L, custom.getColorBright());
    assertEquals(Boolean.TRUE, statuses.get(1).getIsUntested());
    assertEquals(Boolean.TRUE, statuses.get(0).getIsSystem());
  }
}
