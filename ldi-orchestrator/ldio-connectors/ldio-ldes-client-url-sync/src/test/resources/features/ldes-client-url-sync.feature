Feature: Ldio:LdesClientUrlSync applies the grants of an access LDES to a running LDES Client

  The data LDES has 5 buckets. The access LDES grants access to buckets 1 and 2. Both are hosted as static files,
  see src/test/resources/ldes.

  Scenario: Buckets granted on the access LDES are read by the target pipeline
    Given the LDES files in "ldes" are hosted
    And a target LDES Client pipeline that starts from "/data/root.ttl" with dynamic urls
    When I start an access pipeline on "/access/grants.ttl" that syncs its grants to the target pipeline
    Then the target pipeline reads the members of buckets "1, 2"
    And the target pipeline does not read buckets "3, 4, 5"
    When I append "commands/grant-buckets-3-4.ttl" to "/access/grants.ttl"
    Then the target pipeline reads the members of buckets "1, 2, 3, 4"
    And the target pipeline does not read buckets "5"
