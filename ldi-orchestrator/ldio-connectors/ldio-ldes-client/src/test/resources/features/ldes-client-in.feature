Feature: LdesClientIntegrationTest
  As a user
  I want to be able to use an LDES Client as input for LDIO

  Scenario: Reading an LDES Stream
    Given I want to follow the following LDES
      | /exampleData?generatedAtTime=2022-05-03T00:00:00.000Z |
    And I configure this to be of RDF format "application/ld+json"
    When I start an ldes-ldio-in component
    Then All 6 members from the stream are passed to the pipeline
    And I expect 1 REPLICATING, 0 SYNCHRONISING and 1 COMPLETED updates

  Scenario: Reading an Open LDES Stream
    Given I want to follow the following LDES
      | /page-without-relations |
    And I configure this to be of RDF format "application/ld+json"
    When I start an ldes-ldio-in component
    Then All 2 members from the stream are passed to the pipeline
    And I expect 1 REPLICATING, 1 SYNCHRONISING and 0 COMPLETED updates

  Scenario: Reading multiple LDES Streams
    Given I want to follow the following LDES
      | /items/grouped?group=1 |
      | /items/grouped?group=2 |
    When I start an ldes-ldio-in component
    Then All 8 members from the stream are passed to the pipeline
    And I expect 1 REPLICATING, 0 SYNCHRONISING and 1 COMPLETED updates

  Scenario Outline: Reading an LDES Stream with latest state filter enabled
    Given I want to follow the following LDES
      | /exampleData?generatedAtTime=2022-05-03T00:00:00.000Z |
    And I want to add the following properties
      | materialisation.enabled             | true                                      |
      | materialisation.enable-latest-state | <isLatestStateFilterEnabled>              |
    And I configure this to be of RDF format "application/ld+json"
    When I start an ldes-ldio-in component
    Then All <expectedMemberSize> members from the stream are passed to the pipeline

    Examples:
      | isLatestStateFilterEnabled | expectedMemberSize |
      | true                       | 3                  |
      | false                      | 6                  |


  Scenario Outline: Reading an LDES Stream with exactly once filter enabled
    Given I want to follow the following LDES
      | /items/grouped?group=1 |
      | /items/grouped?group=3 |
    And I want to add the following properties
      | enable-exactly-once | <isExactlyOnceFilterEnabled> |
    When I start an ldes-ldio-in component
    Then All <expectedMemberSize> members from the stream are passed to the pipeline

    Examples:
      | isExactlyOnceFilterEnabled | expectedMemberSize |
      | true                       | 4                  |
      | false                      | 8                  |

  Scenario Outline: Adding and removing urls of a running LDES Client with <state> state
    Given I want to follow the following LDES
      | /buckets?bucket=a |
    And The client state is stored in "<state>"
    And I want to add the following properties
      | dynamic-urls   | true |
      | await-new-urls | true |
    When I start an ldes-ldio-in component
    Then All 2 members from the stream are passed to the pipeline
    And The url "/buckets?bucket=a&page=2" is being polled
    When I add the url "/buckets?bucket=b" to the running client
    Then All 4 members from the stream are passed to the pipeline
    When I remove the url "/buckets?bucket=a" from the running client
    Then The url "/buckets?bucket=a&page=2" is not polled anymore
    And The running client lists the following urls
      | /buckets?bucket=a | REMOVED                               |
      | /buckets?bucket=b | IMMUTABLE_WITHOUT_UNPROCESSED_MEMBERS |
    When I add the url "/buckets?bucket=a" to the running client
    Then The url "/buckets?bucket=a&page=2" is being polled

    Examples:
      | state    |
      | memory   |
      | sqlite   |
      | postgres |

  Scenario Outline: Added and removed urls survive a restart with <state> state
    Given I want to follow the following LDES
      | /buckets?bucket=a |
    And The client state is stored in "<state>"
    And I want to add the following properties
      | dynamic-urls   | true |
      | await-new-urls | true |
      | keep-state     | true |
    When I start an ldes-ldio-in component
    Then All 2 members from the stream are passed to the pipeline
    When I add the url "/buckets?bucket=b" to the running client
    Then All 4 members from the stream are passed to the pipeline
    When I remove the url "/buckets?bucket=a" from the running client
    Then The url "/buckets?bucket=a&page=2" is not polled anymore
    When I restart the ldes-ldio-in component
    Then The running client lists the following urls
      | /buckets?bucket=a | REMOVED                               |
      | /buckets?bucket=b | IMMUTABLE_WITHOUT_UNPROCESSED_MEMBERS |
    And The url "/buckets?bucket=a&page=2" is not polled anymore
    And Still 0 members are passed to the pipeline after 3 seconds

    Examples:
      | state    |
      | sqlite   |
      | postgres |

  Scenario: A url added while the LDES Client is halted is applied on resume
    Given I want to follow the following LDES
      | /buckets?bucket=b |
    And I want to add the following properties
      | dynamic-urls   | true |
      | await-new-urls | true |
    When I start an ldes-ldio-in component
    Then All 2 members from the stream are passed to the pipeline
    When I halt the running client
    And I add the url "/buckets?bucket=c" to the running client
    Then Still 2 members are passed to the pipeline after 3 seconds
    When I resume the running client
    Then All 3 members from the stream are passed to the pipeline

  Scenario: The url endpoints reject invalid requests
    Given I want to follow the following LDES
      | /buckets?bucket=b |
    And I want to add the following properties
      | dynamic-urls   | true |
      | await-new-urls | true |
    When I start an ldes-ldio-in component
    Then All 2 members from the stream are passed to the pipeline
    When I post the url "/buckets?bucket=b" to the running client
    Then The response status is 200
    When I post the url "/does-not-exist" to the running client
    Then The response status is 422
    When I post the url "not a url" to the running client
    Then The response status is 400
    When I delete the url "/buckets?bucket=unknown" from the running client
    Then The response status is 404
    When I post the url "/buckets?bucket=c" to pipeline "unknown-pipeline"
    Then The response status is 404
    When I remove the url "/buckets?bucket=b" from the running client
    And The running client lists the following urls
      | /buckets?bucket=b | REMOVED |
    And I delete the url "/buckets?bucket=b" from the running client
    Then The response status is 200

  Scenario: The url endpoints are not available without dynamic-urls
    Given I want to follow the following LDES
      | /buckets?bucket=b |
    When I start an ldes-ldio-in component
    Then All 2 members from the stream are passed to the pipeline
    When I post the url "/buckets?bucket=c" to the running client
    Then The response status is 404
