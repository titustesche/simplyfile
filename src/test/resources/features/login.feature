@e2e @api
Feature: Login
  Only logged in users can work with files, and everyone lists their own files only.

  Scenario: Without a login nothing can be uploaded
    Given the client is not logged in
    When the client uploads "hello.txt" of type "text/plain" with content "hello world"
    Then the client is sent to the login
    And the database contains 0 files
    And the storage contains 0 objects

  Scenario: Without a login files can neither be listed, downloaded nor deleted
    Given the file "hello.txt" of type "text/plain" with content "hello world" exists
    And the client is not logged in
    When the client lists the files
    Then the client is sent to the login
    When the client downloads "hello.txt"
    Then the client is sent to the login
    When the client deletes "hello.txt"
    Then the client is sent to the login
    And the database contains 1 file

  Scenario: A request without a CSRF token is rejected
    Given the file "hello.txt" of type "text/plain" with content "hello world" exists
    When the client deletes "hello.txt" without a CSRF token
    Then the response status is 403
    And the database contains 1 file

  Scenario: Uploaded files belong to the logged in user
    When the client uploads "hello.txt" of type "text/plain" with content "hello world"
    Then the owner of the uploaded file is "max@example.com"

  Scenario: Users only see their own files in the list
    Given the file "from-max.txt" of type "text/plain" with content "hello world" exists
    When Erika logs in
    And the client lists the files
    Then no files are listed
    When Max logs in
    And the client lists the files
    Then the listed files are:
      | filename     | type       | size |
      | from-max.txt | text/plain | 11   |
