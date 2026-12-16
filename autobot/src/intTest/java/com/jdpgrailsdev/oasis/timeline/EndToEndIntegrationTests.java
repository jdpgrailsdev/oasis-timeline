/*
 * Licensed to the Apache Software Foundation (ASF) under one
 * or more contributor license agreements.  See the NOTICE file
 * distributed with this work for additional information
 * regarding copyright ownership.  The ASF licenses this file
 * to you under the Apache License, Version 2.0 (the
 * "License"); you may not use this file except in compliance
 * with the License.  You may obtain a copy of the License at
 *
 * http://www.apache.org/licenses/LICENSE-2.0
 *
 * Unless required by applicable law or agreed to in writing,
 * software distributed under the License is distributed on an
 * "AS IS" BASIS, WITHOUT WARRANTIES OR CONDITIONS OF ANY
 * KIND, either express or implied.  See the License for the
 * specific language governing permissions and limitations
 * under the License.
 */

package com.jdpgrailsdev.oasis.timeline;

import static com.github.tomakehurst.wiremock.client.WireMock.getAllServeEvents;
import static com.github.tomakehurst.wiremock.client.WireMock.okJson;
import static com.github.tomakehurst.wiremock.client.WireMock.post;
import static com.github.tomakehurst.wiremock.client.WireMock.postRequestedFor;
import static com.github.tomakehurst.wiremock.client.WireMock.stubFor;
import static com.github.tomakehurst.wiremock.client.WireMock.urlEqualTo;
import static com.github.tomakehurst.wiremock.client.WireMock.verify;
import static com.jdpgrailsdev.oasis.timeline.WireMockInitializer.TEST_PORT;
import static com.jdpgrailsdev.oasis.timeline.client.BlueSkyClientKt.BLUE_SKY_CREATE_RECORD_URI;
import static com.jdpgrailsdev.oasis.timeline.client.BlueSkyClientKt.BLUE_SKY_CREATE_SESSION_URI;
import static com.jdpgrailsdev.oasis.timeline.client.BlueSkyClientKt.BLUE_SKY_GET_PROFILE_URI;
import static com.jdpgrailsdev.oasis.timeline.util.TwitterApiUtilsKt.ACCESS_TOKEN_KEY;
import static com.jdpgrailsdev.oasis.timeline.util.TwitterApiUtilsKt.REFRESH_TOKEN_KEY;
import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.startsWith;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.junit.jupiter.api.Assertions.fail;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;
import static org.springframework.http.HttpHeaders.LOCATION;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.github.scribejava.core.model.OAuth2AccessToken;
import com.github.tomakehurst.wiremock.WireMockServer;
import com.github.tomakehurst.wiremock.client.WireMock;
import com.github.tomakehurst.wiremock.stubbing.ServeEvent;
import com.github.tomakehurst.wiremock.verification.LoggedRequest;
import com.jdpgrailsdev.oasis.timeline.client.BlueSkyCreateRecordRequest;
import com.jdpgrailsdev.oasis.timeline.config.IntegrationTestConfiguration;
import com.jdpgrailsdev.oasis.timeline.context.StartupApplicationListener;
import com.jdpgrailsdev.oasis.timeline.data.PostTarget;
import com.jdpgrailsdev.oasis.timeline.data.TimelineDataType;
import com.jdpgrailsdev.oasis.timeline.exception.SecurityException;
import com.jdpgrailsdev.oasis.timeline.mocks.MockDateUtils;
import com.jdpgrailsdev.oasis.timeline.schedule.PostTimelineEventScheduler;
import com.jdpgrailsdev.oasis.timeline.service.DataStoreService;
import com.jdpgrailsdev.oasis.timeline.service.DataStoreServiceKt;
import com.jdpgrailsdev.oasis.timeline.util.TwitterApiUtils;
import com.twitter.clientlib.ApiException;
import com.twitter.clientlib.JSON;
import com.twitter.clientlib.TwitterCredentialsOAuth2;
import com.twitter.clientlib.model.TweetCreateRequest;
import java.io.IOException;
import java.nio.file.Files;
import java.time.LocalDate;
import java.time.ZoneId;
import java.time.ZonedDateTime;
import java.time.format.TextStyle;
import java.util.List;
import java.util.Locale;
import java.util.Optional;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.event.ContextRefreshedEvent;
import org.springframework.core.io.ClassPathResource;
import org.springframework.data.redis.core.RedisTemplate;
import org.springframework.mock.web.MockHttpSession;
import org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.ContextConfiguration;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.util.StringUtils;
import org.springframework.web.util.UriComponentsBuilder;

@ActiveProfiles("test")
@SpringBootTest(classes = {IntegrationTestConfiguration.class})
@AutoConfigureMockMvc
@ContextConfiguration(initializers = {WireMockInitializer.class})
class EndToEndIntegrationTests {

  public static final String AUTH_USERNAME = "test";
  public static final String AUTH_PASSWORD = "test";
  private static final String BLUESKY_CREATE_RECORD_RESPONSE_FILE =
      "/bluesky_create_record_response.json";
  private static final String BLUESKY_CREATE_SESSION_RESPONSE_FILE =
      "/bluesky_create_session_response.json";
  private static final String BLUESKY_GET_PROFILE_RESPONSE_FILE =
      "/bluesky_get_profile_response.json";
  private static final String RECORD_BODY_MESSAGE = "expected record message body";
  private static final String SIZE_ASSERTION_MESSAGE = "expected number of tweets produced";
  private static final String TWEET_BODY_MESSAGE = "expected tweet message body";
  private static final String TWITTER_OAUTH2_RESPONSE_FILE = "/twitter_oauth2_response.json";
  private static final String TWITTER_OAUTH2_CALLBACK_URL = "/2/oauth2/callback";
  private static final String TWITTER_OAUTH2_TOKEN_URI = "/2/oauth2/token";
  private static final String TWITTER_RESPONSE_FILE = "/twitter_response.json";
  private static final String TWITTER_URI = "/2/tweets";

  @SuppressWarnings("UnusedDeclaration")
  @Autowired
  private ObjectMapper objectMapper;

  @SuppressWarnings("UnusedDeclaration")
  @Autowired
  private PostTimelineEventScheduler scheduler;

  @SuppressWarnings("UnusedDeclaration")
  @Autowired
  private MockDateUtils dateUtils;

  @SuppressWarnings("UnusedDeclaration")
  @Autowired
  private DataStoreService dataStoreService;

  @SuppressWarnings("UnusedDeclaration")
  @Autowired
  private MockMvc mockMvc;

  @SuppressWarnings("UnusedDeclaration")
  @Value("${spring.data.redis.prefix}")
  private String prefix;

  @SuppressWarnings("UnusedDeclaration")
  @Autowired
  private RedisTemplate<String, String> redisTemplate;

  @SuppressWarnings("UnusedDeclaration")
  @Autowired
  private StartupApplicationListener startupApplicationListener;

  @SuppressWarnings("UnusedDeclaration")
  @Autowired
  private TwitterApiUtils twitterApiUtils;

  @SuppressWarnings("UnusedDeclaration")
  @Autowired
  private TwitterCredentialsOAuth2 twitterCredentials;

  @SuppressWarnings("UnusedDeclaration")
  @Autowired
  private WireMockServer wireMockServer;

  @BeforeAll
  static void setupAll() {
    WireMock.configureFor("localhost", TEST_PORT);
  }

  @AfterAll // you're my Wonderwall
  static void tearDown() {
    WireMock.shutdownServer();
  }

  @BeforeEach
  void setup() throws IOException {
    createPostStubs();
  }

  @AfterEach
  void cleanup() {
    dateUtils.reset();
    wireMockServer.resetAll();
    redisTemplate.delete(DataStoreServiceKt.generateKey(prefix, ACCESS_TOKEN_KEY));
    redisTemplate.delete(DataStoreServiceKt.generateKey(prefix, REFRESH_TOKEN_KEY));
    twitterCredentials.setTwitterOauth2AccessToken(null);
    twitterCredentials.setTwitterOauth2RefreshToken(null);
  }

  @Test
  @DisplayName(
      "test that when the scheduler is invoked for a date with timeline events, the events are"
          + " published to BlueSky")
  void testSchedulingBlueSky() throws IOException {
    dateUtils.setToday("October 2");
    scheduler.publishTimelinePost(PostTarget.BLUESKY);

    verify(4, postRequestedFor(urlEqualTo(BLUE_SKY_CREATE_RECORD_URI)));

    final List<ServeEvent> serveEventList = getServeEvents(PostTarget.BLUESKY);
    assertEquals(4, serveEventList.size(), SIZE_ASSERTION_MESSAGE);

    final String record1 =
        """
        #OnThisDay in 1995, Oasis release '(What's the Story) Morning Glory?', their \
        second studio album, on Creation Records.  The album would propel the band to \
        a worldwide fame, selling over 12 million copies around the world.\


        @creationrecords.bsky.social #OTD #Oasis #TodayInMusic #britpop\
        """;
    validateRecord(record1, serveEventList.get(3).getRequest());

    final String record2 =
        "#OnThisDay in 2016, 'Oasis: Supersonic' premieres at the Manchester Odeon "
            + "Printworks in Manchester, UK.  The event is attended by Liam Gallagher, Paul "
            + "\"Bonehead\" Arthurs and director Mat Whitecross.  Liam, Bonehead and Mat take "
            + "part in a Q&A with the...";
    validateRecord(record2, serveEventList.get(2).getRequest());

    final String record3 =
        """
        ... audience after the screening of the film.\


        @boneheadspage.bsky.social #OTD #Oasis #TodayInMusic #britpop\
        """;
    validateRecord(record3, serveEventList.get(1).getRequest());

    final String record4 =
        """
        #OnThisDay in 2024, Oasis announces that due to overwhelming demand, additional\
         dates have been added to the North American leg of their upcoming "Live 25"\
         world reunion tour. The dates include an extra night in Toronto, New Jersey, Los\
         Angeles and Mexico City.

        #OTD #Oasis #TodayInMusic #britpop\
        """;
    validateRecord(record4, serveEventList.get(0).getRequest());
  }

  @Test
  @DisplayName(
      "test that when the scheduler is invoked for a date with timeline events, the events are"
          + " published to Twitter")
  void testSchedulingTweets() throws IOException {
    dateUtils.setToday("October 2");
    scheduler.publishTimelinePost(PostTarget.TWITTER);

    verify(5, postRequestedFor(urlEqualTo(TWITTER_URI)));

    final List<ServeEvent> serveEventList = getServeEvents(PostTarget.TWITTER);
    assertEquals(5, serveEventList.size(), SIZE_ASSERTION_MESSAGE);

    final String tweet1 =
        TimelineDataType.RELEASES.getEmoji(true)
            + " #OnThisDay in 1995, @Oasis release '(What's the Story) Morning Glory?', their "
            + "second studio album, on Creation Records.  The album would propel the band to a "
            + "worldwide fame, selling over 12 million copies around the world."
            + "\n\n@creationrecords #OTD #Oasis #TodayInMusic #britpop";
    validateTweet(tweet1, serveEventList.get(4).getRequest());

    final String tweet2 =
        TimelineDataType.NOTEWORTHY.getEmoji(true)
            + " #OnThisDay in 2016, '@Oasis: Supersonic' premieres at the Manchester Odeon "
            + "Printworks in Manchester, UK.  The event is attended by Liam Gallagher, Paul "
            + "\"Bonehead\" Arthurs and director Mat Whitecross.  Liam, Bonehead and Mat take "
            + "part in a Q&A with the audience after...";
    validateTweet(tweet2, serveEventList.get(3).getRequest());

    final String tweet3 =
        """
        ... the screening of the film.\


        @boneheadspage @liamGallagher @matwhitecross #OTD #Oasis #TodayInMusic #britpop\
        """;
    validateTweet(tweet3, serveEventList.get(2).getRequest());

    final String tweet4 =
        TimelineDataType.NOTEWORTHY.getEmoji(true)
            + " #OnThisDay in 2024, @Oasis announces that due to overwhelming demand, additional"
            + " dates have been added to the North American leg of their upcoming \"Live 25\""
            + " world reunion tour. The dates include an extra night in Toronto, New Jersey, Los"
            + " Angeles and...";
    validateTweet(tweet4, serveEventList.get(1).getRequest());

    final String tweet5 =
        """
        ... Mexico City.

        #OTD #Oasis #TodayInMusic #britpop\
        """;
    validateTweet(tweet5, serveEventList.get(0).getRequest());
  }

  @Test
  @DisplayName(
      "test that when the scheduler is invoked for a date with timeline events and the generated"
          + " record exceeds the size limit, the event is split and published to BlueSky")
  void testSchedulingRecordsExceedingTheLimit() throws IOException {
    dateUtils.setToday("April 24");
    scheduler.publishTimelinePost(PostTarget.BLUESKY);

    verify(3, postRequestedFor(urlEqualTo(BLUE_SKY_CREATE_RECORD_URI)));

    final List<ServeEvent> serveEventList = getServeEvents(PostTarget.BLUESKY);
    assertEquals(3, serveEventList.size(), SIZE_ASSERTION_MESSAGE);

    final String record1 =
        "#OnThisDay in 1995, Oasis release 'Some Might Say', the first single from the "
            + "forthcoming album '(What's The Story) Morning Glory?', on Creation Records.  It "
            + "would go on to become Oasis's first number one single and is the last recording "
            + "to feature the...";
    validateRecord(record1, serveEventList.get(2).getRequest());

    final String record2 =
        """
        ... original lineup.  The single includes the b-sides 'Talk Tonight', 'Acquiesce' and \
        'Headshrinker'.\


        @creationrecords.bsky.social #OTD #Oasis #TodayInMusic #britpop\
        """;
    validateRecord(record2, serveEventList.get(1).getRequest());

    final String record3 =
        """
        #OnThisDay in 1995, Oasis release the music video for 'Some Might Say'.  \
        The video is directed by Stuart Fryer.\


        #OTD #Oasis #TodayInMusic #britpop\
        """;
    validateRecord(record3, serveEventList.get(0).getRequest());
  }

  @Test
  @DisplayName(
      "test that when the scheduler is invoked for a date with timeline events and the generated"
          + " tweet exceeds the size limit, the event is split and published to Twitter")
  void testSchedulingTweetsExceedingTheLimit() throws IOException {
    dateUtils.setToday("April 24");
    scheduler.publishTimelinePost(PostTarget.TWITTER);

    verify(3, postRequestedFor(urlEqualTo(TWITTER_URI)));

    final List<ServeEvent> serveEventList = getServeEvents(PostTarget.TWITTER);
    assertEquals(3, serveEventList.size(), SIZE_ASSERTION_MESSAGE);

    final String tweet1 =
        TimelineDataType.RELEASES.getEmoji(true)
            + " #OnThisDay in 1995, @Oasis release 'Some Might Say', the first single from "
            + "the forthcoming album '(What's The Story) Morning Glory?', on Creation "
            + "Records.  It would go on to become @Oasis's first number one single and is "
            + "the last recording to...";
    validateTweet(tweet1, serveEventList.get(2).getRequest());

    final String tweet2 =
        """
        ... feature the original lineup.  The single \
        includes the b-sides 'Talk Tonight', 'Acquiesce' and 'Headshrinker'.\


        @creationrecords #OTD #Oasis #TodayInMusic #britpop\
        """;
    validateTweet(tweet2, serveEventList.get(1).getRequest());

    final String tweet3 =
        TimelineDataType.VIDEOS.getEmoji(true)
            + " #OnThisDay in 1995, @Oasis release the music video for 'Some Might Say'.  "
            + "The video is directed by Stuart Fryer."
            + "\n\n#OTD #Oasis #TodayInMusic #britpop";
    validateTweet(tweet3, serveEventList.get(0).getRequest());
  }

  @Test
  @DisplayName(
      "test that when the scheduler is invoked for a date with timeline events that should include"
          + " mentions, the events are published to BlueSky with the mentions included")
  void testSchedulingRecordsWithMentions() throws IOException {
    dateUtils.setToday("August 18");
    scheduler.publishTimelinePost(PostTarget.BLUESKY);

    verify(7, postRequestedFor(urlEqualTo(BLUE_SKY_CREATE_RECORD_URI)));

    final List<ServeEvent> serveEventList = getServeEvents(PostTarget.BLUESKY);
    assertEquals(7, serveEventList.size(), SIZE_ASSERTION_MESSAGE);

    final String record1 =
        "#OnThisDay in 1994, Noel Gallagher, Liam Gallagher and Paul \"Bonehead\" Arthurs "
            + "appear on MTV's Most Wanted to promote the release of their upcoming debut album "
            + "'Definitely Maybe' and a live show later that evening at the Astoria Theatre in "
            + "London, UK.  After a short interview with host...";
    validateRecord(record1, serveEventList.get(6).getRequest());

    final String record2 =
        """
        ... Davina McCall, the trio perform \
        'Whatever' and 'Live Forever'.  The performance is notable as Bonehead accompanies \
        Noel and Liam on the piano instead of his customary rhythm guitar.\


        @boneheadspage.bsky.social @noelgallagherlive.bsky.social \
        #OTD #Oasis #TodayInMusic #britpop\
        """;
    validateRecord(record2, serveEventList.get(5).getRequest());

    final String record3 =
        "#OnThisDay in 1996, Noel Gallagher joins Paul Weller and Jools Holland on "
            + "stage at the first V Festival in Hylands Park, Chelmsford, UK to play 'Eye of "
            + "the Storm'.  During the song, Noel asks the crowd to \"show your appreciation\" "
            + "and informs the crowd that \"Alan White's brother\"...";
    validateRecord(record3, serveEventList.get(4).getRequest());

    final String record4 =
        """
        ... (Steve White) is on drums.  Paul Weller returns\
         the favor by thanking "Mr. Liam Gallagher" after the jam.  It would be another\
         nine years before Oasis would finally appear at the festival in 2005.

        @noelgallagherlive.bsky.social #OTD #Oasis #TodayInMusic #britpop\
        """;
    validateRecord(record4, serveEventList.get(3).getRequest());

    final String record5 =
        """
        #OnThisDay in 2022, the British Phonographic Industry certifies 'Time Flies\
         1994-2009' album sales as 5x Platinum.

        #OTD #Oasis #TodayInMusic #britpop\
        """;
    validateRecord(record5, serveEventList.get(2).getRequest());

    final String record6 =
        "#OnThisDay in 2026, Oasis and Disney release the full movie trailer for 'Oasis: "
            + "Don't Look Back In Anger', the documentary about the Live '25 reunion tour.  "
            + "The release coincides with tickets going on sale for the theatrical release of "
            + "the documentary around the world...";
    validateRecord(record6, serveEventList.get(1).getRequest());

    final String record7 =
        """
        ... in September.

        #OTD #Oasis #TodayInMusic #britpop\
        """;
    validateRecord(record7, serveEventList.get(0).getRequest());
  }

  @Test
  @DisplayName(
      "test that when the scheduler is invoked for a date with timeline events that should include"
          + " mentions, the events are published to Twitter with the mentions included")
  void testSchedulingTweetsWithMentions() throws IOException {
    dateUtils.setToday("August 18");
    scheduler.publishTimelinePost(PostTarget.TWITTER);

    verify(9, postRequestedFor(urlEqualTo(TWITTER_URI)));

    final List<ServeEvent> serveEventList = getServeEvents(PostTarget.TWITTER);
    assertEquals(9, serveEventList.size(), SIZE_ASSERTION_MESSAGE);

    final String tweet1 =
        TimelineDataType.NOTEWORTHY.getEmoji(true)
            + " #OnThisDay in 1994, Noel Gallagher, Liam Gallagher and Paul \"Bonehead\" "
            + "Arthurs appear on MTV's Most Wanted to promote the release of their upcoming "
            + "debut album 'Definitely Maybe' and a live show later that evening at the "
            + "Astoria Theatre in...";
    validateTweet(tweet1, serveEventList.get(8).getRequest());

    final String tweet2 =
        """
        ... London, UK.  After a short \
        interview with host Davina McCall, the trio perform 'Whatever' and 'Live \
        Forever'.  The performance is notable as Bonehead accompanies Noel and Liam on \
        the piano instead of his customary rhythm guitar.

        @boneheadspage...\
        """;
    validateTweet(tweet2, serveEventList.get(7).getRequest());

    final String tweet3 =
        "... @liamGallagher @noelgallagher " + "@ThisisDavina #OTD #Oasis #TodayInMusic #britpop";
    validateTweet(tweet3, serveEventList.get(6).getRequest());

    final String tweet4 =
        TimelineDataType.NOTEWORTHY.getEmoji(true)
            + " #OnThisDay in 1996, Noel Gallagher joins Paul Weller and Jools Holland on "
            + "stage at the first V Festival in Hylands Park, Chelmsford, UK to play 'Eye of "
            + "the Storm'.  During the song, Noel asks the crowd to \"show your appreciation\" "
            + "and informs the...";
    validateTweet(tweet4, serveEventList.get(5).getRequest());

    final String tweet5 =
        """
        ... crowd that "Alan White's brother" (Steve White) is on drums.  Paul Weller returns\
         the favor by thanking "Mr. Liam Gallagher" after the jam.  It would be another\
         nine years before @Oasis would finally appear at the festival in 2005.

        @drummerwhitey...\
        """;
    validateTweet(tweet5, serveEventList.get(4).getRequest());

    final String tweet6 =
        "... @liamGallagher @noelgallagher @paulwellerHQ #OTD #Oasis #TodayInMusic #britpop";
    validateTweet(tweet6, serveEventList.get(3).getRequest());

    final String tweet7 =
        TimelineDataType.CERTIFICATIONS.getEmoji(true)
            + " #OnThisDay in 2022, the British Phonographic Industry certifies 'Time Flies"
            + " 1994-2009' album sales as 5x Platinum.\n"
            + "\n"
            + "@bpi_music #OTD #Oasis #TodayInMusic #britpop";
    validateTweet(tweet7, serveEventList.get(2).getRequest());

    final String tweet8 =
        TimelineDataType.NOTEWORTHY.getEmoji(true)
            + " #OnThisDay in 2026, @Oasis and Disney release the full movie trailer for "
            + "'@Oasis: Don't Look Back In Anger', the documentary about the Live '25 reunion "
            + "tour.  The release coincides with tickets going on sale for the theatrical "
            + "release of the documentary around the world...";
    validateTweet(tweet8, serveEventList.get(1).getRequest());

    final String tweet9 =
        """
        ... in September.

        #OTD #Oasis #TodayInMusic #britpop\
        """;
    validateTweet(tweet9, serveEventList.get(0).getRequest());
  }

  @Test
  @DisplayName(
      "test that when the scheduled task is invoked for each date on the calendar, the task is"
          + " executed")
  void testSchedulingSpecificDate() {
    final LocalDate end = LocalDate.of(2021, 1, 1);
    for (LocalDate date = LocalDate.of(2020, 1, 1); date.isBefore(end); date = date.plusDays(1)) {
      final ZonedDateTime localDate = date.atStartOfDay(ZoneId.systemDefault());
      final String today =
          localDate.getMonth().getDisplayName(TextStyle.FULL, Locale.ENGLISH)
              + " "
              + localDate.getDayOfMonth();

      dateUtils.setToday(today);
      scheduler.publishTimelinePost();
    }

    verify(postRequestedFor(urlEqualTo(BLUE_SKY_CREATE_RECORD_URI)));
    verify(postRequestedFor(urlEqualTo(TWITTER_URI)));

    final List<ServeEvent> blueSkyEventList = getServeEvents(PostTarget.BLUESKY);
    final List<ServeEvent> twitterEventList = getServeEvents(PostTarget.TWITTER);
    assertRequests(blueSkyEventList, PostTarget.BLUESKY);
    assertRequests(twitterEventList, PostTarget.TWITTER);
  }

  @Test
  @DisplayName("test that Twitter handle replacement works for names that end with an apostrophe")
  void testTwitterHandleReplacement() throws IOException {
    createPostStubs();

    dateUtils.setToday("May 7");
    scheduler.publishTimelinePost();

    verify(2, postRequestedFor(urlEqualTo(TWITTER_URI)));

    final List<ServeEvent> serveEventList = getServeEvents(PostTarget.TWITTER);
    assertEquals(2, serveEventList.size(), SIZE_ASSERTION_MESSAGE);

    final String tweet1 =
        TimelineDataType.NOTEWORTHY.getEmoji(true)
            + " #OnThisDay in 1996, @Oasis appear on Chris Evans' Radio 1 Breakfast Show and "
            + "announce that they will be playing two nights at Knebworth in August."
            + "\n\n@achrisevans #OTD #Oasis #TodayInMusic #britpop";
    validateTweet(tweet1, serveEventList.get(0).getRequest());

    final String tweet2 =
        TimelineDataType.NOTEWORTHY.getEmoji(true)
            + " #OnThisDay in 1994, Maggie Mouzakitis attends her first @Oasis gig as the "
            + "band's tour manager at their show at The Old Trout in Windsor, "
            + "Berkshire, UK."
            + "\n\n#OTD #Oasis #TodayInMusic #britpop";
    validateTweet(tweet2, serveEventList.get(1).getRequest());
  }

  @Test
  void testCredentialLoadOnStartup() throws SecurityException {
    final String accessToken = "accessToken";
    final String refreshToken = "refreshToken";
    dataStoreService.setValue(ACCESS_TOKEN_KEY, accessToken);
    dataStoreService.setValue(REFRESH_TOKEN_KEY, refreshToken);

    // Check the credentials before the listener runs to assert that they are not yet retrieved/set
    final TwitterCredentialsOAuth2 twitterCredentialsBefore =
        twitterApiUtils.getTwitterCredentials();
    assertFalse(StringUtils.hasText(twitterCredentialsBefore.getTwitterOauth2AccessToken()));
    assertFalse(StringUtils.hasText(twitterCredentialsBefore.getTwitterOauth2RefreshToken()));

    startupApplicationListener.onApplicationEvent(mock(ContextRefreshedEvent.class));

    // Check the credentials after the listener urns to assert that they are now set in memory
    final TwitterCredentialsOAuth2 twitterCredentialsAfter =
        twitterApiUtils.getTwitterCredentials();
    assertEquals(accessToken, twitterCredentialsAfter.getTwitterOauth2AccessToken());
    assertEquals(refreshToken, twitterCredentialsAfter.getTwitterOauth2RefreshToken());
  }

  @Test
  void testCredentialLoadOnStartupCredentialsNotInDataStore() {
    final TwitterCredentialsOAuth2 twitterCredentialsBefore =
        twitterApiUtils.getTwitterCredentials();
    assertFalse(StringUtils.hasText(twitterCredentialsBefore.getTwitterOauth2AccessToken()));
    assertFalse(StringUtils.hasText(twitterCredentialsBefore.getTwitterOauth2RefreshToken()));

    startupApplicationListener.onApplicationEvent(mock(ContextRefreshedEvent.class));

    final TwitterCredentialsOAuth2 twitterCredentialsAfter =
        twitterApiUtils.getTwitterCredentials();
    assertFalse(StringUtils.hasText(twitterCredentialsAfter.getTwitterOauth2AccessToken()));
    assertFalse(StringUtils.hasText(twitterCredentialsAfter.getTwitterOauth2RefreshToken()));
  }

  @Test
  void testCredentialsWrittenToDataStoreOnRefresh() throws ApiException, SecurityException {
    final String accessToken = "accessToken";
    final String refreshToken = "refreshToken";
    final OAuth2AccessToken oAuth2AccessToken = mock(OAuth2AccessToken.class);

    when(oAuth2AccessToken.getAccessToken()).thenReturn(accessToken);
    when(oAuth2AccessToken.getRefreshToken()).thenReturn(refreshToken);

    final TwitterCredentialsOAuth2 twitterCredentialsBefore =
        twitterApiUtils.getTwitterCredentials();
    assertFalse(StringUtils.hasText(twitterCredentialsBefore.getTwitterOauth2AccessToken()));
    assertFalse(StringUtils.hasText(twitterCredentialsBefore.getTwitterOauth2RefreshToken()));

    twitterApiUtils.updateAccessTokens(oAuth2AccessToken);

    final Optional<String> updatedAccessToken = dataStoreService.getValue(ACCESS_TOKEN_KEY);
    final Optional<String> updatedRefreshToken = dataStoreService.getValue(REFRESH_TOKEN_KEY);

    assertTrue(updatedAccessToken.isPresent());
    assertTrue(updatedRefreshToken.isPresent());
    assertEquals(accessToken, updatedAccessToken.get());
    assertEquals(refreshToken, updatedRefreshToken.get());

    final TwitterCredentialsOAuth2 twitterCredentialsAfter =
        twitterApiUtils.getTwitterCredentials();
    assertEquals(accessToken, twitterCredentialsAfter.getTwitterOauth2AccessToken());
    assertEquals(refreshToken, twitterCredentialsAfter.getTwitterOauth2RefreshToken());
  }

  @Test
  @SuppressWarnings("PMD.JUnitTestsShouldIncludeAssert")
  void testManualAuthorization() throws Exception {
    mockMvc
        .perform(
            get("/oauth2/authorize")
                .with(
                    SecurityMockMvcRequestPostProcessors.user(AUTH_USERNAME)
                        .password(AUTH_PASSWORD)))
        .andExpect(status().is3xxRedirection())
        .andExpect(
            header()
                .string(
                    LOCATION,
                    startsWith(
                        "https://twitter.com/i/oauth2/authorize?code_challenge=challenge&code_challenge_method=PLAIN&response_type=code&client_id=clientid&redirect_uri=http%3A%2F%2Flocalhost%3A8080%2Foauth2%2Fcallback&scope=offline.access%20tweet.read%20tweet.write%20users.read&state=")));
  }

  @Test
  @SuppressWarnings("PMD.JUnitTestsShouldIncludeAssert")
  void testManualAuthorizationCallback() throws Exception {
    final String oauth2Response =
        new String(
            Files.readAllBytes(
                new ClassPathResource(TWITTER_OAUTH2_RESPONSE_FILE).getFile().toPath()));

    stubFor(post(urlEqualTo(TWITTER_OAUTH2_TOKEN_URI)).willReturn(okJson(oauth2Response)));
    stubFor(post(urlEqualTo(TWITTER_OAUTH2_CALLBACK_URL)).willReturn(okJson(oauth2Response)));

    final MvcResult authorization =
        mockMvc
            .perform(
                get("/oauth2/authorize")
                    .with(
                        SecurityMockMvcRequestPostProcessors.user(AUTH_USERNAME)
                            .password(AUTH_PASSWORD)))
            .andExpect(status().is3xxRedirection())
            .andReturn();
    final String state =
        UriComponentsBuilder.fromUriString(authorization.getResponse().getHeader(LOCATION))
            .build()
            .getQueryParams()
            .getFirst("state");

    mockMvc
        .perform(
            get("/oauth2/callback")
                .param("code", "code")
                .param("state", state)
                .session((MockHttpSession) authorization.getRequest().getSession(false))
                .with(
                    SecurityMockMvcRequestPostProcessors.user(AUTH_USERNAME)
                        .password(AUTH_PASSWORD)))
        .andExpect(status().isOk())
        .andExpect(content().string(containsString("OK")));
  }

  private void validateRecord(final String record, final LoggedRequest loggedRequest)
      throws JsonProcessingException {
    final String request = decodeRequest(loggedRequest, PostTarget.BLUESKY);
    assertEquals(record, request, RECORD_BODY_MESSAGE);
  }

  private void validateTweet(final String tweet, final LoggedRequest loggedRequest)
      throws JsonProcessingException {
    final String request = decodeRequest(loggedRequest, PostTarget.TWITTER);
    assertEquals(tweet, request, TWEET_BODY_MESSAGE);
  }

  private String decodeRequest(final LoggedRequest request, final PostTarget postTarget)
      throws JsonProcessingException {
    if (postTarget == PostTarget.BLUESKY) {
      return objectMapper
          .readValue(request.getBodyAsString(), BlueSkyCreateRecordRequest.class)
          .getRecord()
          .getText();
    } else {
      final TweetCreateRequest createRequest =
          JSON.deserialize(request.getBodyAsString(), TweetCreateRequest.class);
      return createRequest.getText();
    }
  }

  private void assertRequests(final List<ServeEvent> eventList, final PostTarget postTarget) {
    eventList.forEach(event -> {
      try {
        assertTrue(
            decodeRequest(event.getRequest(), postTarget).length() <= postTarget.getLimit(),
            SIZE_ASSERTION_MESSAGE);
      } catch (final Exception e) {
        fail(e);
      }
    });
  }

  private void createPostStubs() throws IOException {
    final String blueSkyResponse =
        new String(
            Files.readAllBytes(
                new ClassPathResource(BLUESKY_CREATE_RECORD_RESPONSE_FILE).getFile().toPath()));
    final String blueSkySessionResponse =
        new String(
            Files.readAllBytes(
                new ClassPathResource(BLUESKY_CREATE_SESSION_RESPONSE_FILE).getFile().toPath()));
    final String blueSkyProfileResponse =
        new String(
            Files.readAllBytes(
                new ClassPathResource(BLUESKY_GET_PROFILE_RESPONSE_FILE).getFile().toPath()));
    final String twitterResponse =
        new String(
            Files.readAllBytes(new ClassPathResource(TWITTER_RESPONSE_FILE).getFile().toPath()));

    stubFor(post(urlEqualTo(TWITTER_URI)).willReturn(okJson(twitterResponse)));
    stubFor(
        post(urlEqualTo(BLUE_SKY_CREATE_SESSION_URI)).willReturn(okJson(blueSkySessionResponse)));
    stubFor(post(urlEqualTo(BLUE_SKY_CREATE_RECORD_URI)).willReturn(okJson(blueSkyResponse)));
    stubFor(
        com.github.tomakehurst.wiremock.client.WireMock.get(
                urlEqualTo(BLUE_SKY_GET_PROFILE_URI + "?actor=noelgallagherlive.bsky.social"))
            .willReturn(okJson(blueSkyProfileResponse)));
    stubFor(
        com.github.tomakehurst.wiremock.client.WireMock.get(
                urlEqualTo(BLUE_SKY_GET_PROFILE_URI + "?actor=creationrecords.bsky.social"))
            .willReturn(okJson(blueSkyProfileResponse)));
    stubFor(
        com.github.tomakehurst.wiremock.client.WireMock.get(
                urlEqualTo(BLUE_SKY_GET_PROFILE_URI + "?actor=boneheadspage.bsky.social"))
            .willReturn(okJson(blueSkyProfileResponse)));
  }

  private List<ServeEvent> getServeEvents(final PostTarget postTarget) {
    final String uri = postTarget == PostTarget.BLUESKY ? BLUE_SKY_CREATE_RECORD_URI : TWITTER_URI;
    return getAllServeEvents().stream().filter(e -> e.getRequest().getUrl().contains(uri)).toList();
  }
}
