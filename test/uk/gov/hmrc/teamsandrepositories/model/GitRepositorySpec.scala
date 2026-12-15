/*
 * Copyright 2023 HM Revenue & Customs
 *
 * Licensed under the Apache License, Version 2.0 (the "License");
 * you may not use this file except in compliance with the License.
 * You may obtain a copy of the License at
 *
 *     http://www.apache.org/licenses/LICENSE-2.0
 *
 * Unless required by applicable law or agreed to in writing, software
 * distributed under the License is distributed on an "AS IS" BASIS,
 * WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied.
 * See the License for the specific language governing permissions and
 * limitations under the License.
 */

package uk.gov.hmrc.teamsandrepositories.model

import org.scalatest.matchers.should.Matchers
import org.scalatest.prop.TableDrivenPropertyChecks.forAll
import org.scalatest.prop.Tables.Table
import org.scalatest.wordspec.AnyWordSpec
import play.api.libs.json.JsObject
import uk.gov.hmrc.teamsandrepositories.connector.GhRepository
import uk.gov.hmrc.teamsandrepositories.connector.GhRepository.RepoTypeHeuristics

import java.time.Instant

class GitRepositorySpec extends AnyWordSpec with Matchers:

  private val heuristics = RepoTypeHeuristics(
    prototypeInName = false,
    testsInName = false,
    hasApplicationConf = true,
    hasDeployProperties = false,
    hasProcfile = false,
    hasSrcMainScala = false,
    hasSrcMainJava = false,
    hasPomXml = false,
    hasTags = false
  )

  private val repository = GhRepository(
    name = "example-api-tests",
    htmlUrl = "https://github.com/hmrc/example-api-tests",
    fork = false,
    createdDate = Instant.parse("2024-01-01T00:00:00Z"),
    pushedAt = Instant.parse("2024-02-01T00:00:00Z"),
    isPrivate = false,
    language = None,
    isArchived = false,
    defaultBranch = "main",
    branchProtection = None,
    repositoryYamlText = None,
    repoTypeHeuristics = heuristics
  )

  "GitRepository.fromGhRepository" should:
    "parse manifest details, preserve the original YAML, and map GitHub fields" in:
      val yaml = "type: service\nserviceNowMapping: some-mapping\nowning-teams: [z-team, a-team]\n"
      val result = GitRepository.fromGhRepository(repository.copy(repositoryYamlText = Some(yaml)))

      result.organisation shouldBe Some(Organisation.Mdtp)
      result.serviceNowMapping shouldBe Some("some-mapping")
      result.repositoryYamlText shouldBe Some(yaml)
      result.owningTeams shouldBe Seq("a-team", "z-team")
      result.testType shouldBe Some(TestType.Acceptance)
      result.url shouldBe repository.htmlUrl
      result.createdDate shouldBe repository.createdDate
      result.lastActiveDate shouldBe repository.pushedAt

    "retain fallback behavior for missing and malformed manifests" in:
      val cases = Table(
        ("caseName", "yaml"),
        ("missing manifest", None),
        ("malformed manifest", Some("serviceNowMapping: ["))
      )
      forAll(cases): (caseName, yaml) =>
        withClue(s"$caseName: "):
          val result = GitRepository.fromGhRepository(repository.copy(repositoryYamlText = yaml))
          result.organisation shouldBe None
          result.repoType shouldBe RepoType.Other
          result.serviceNowMapping shouldBe None
          result.repositoryYamlText shouldBe yaml
          result.testType shouldBe Some(TestType.Acceptance)

    "prefer manifest types over heuristics and inferred test types" in:
      val result = GitRepository.fromGhRepository(
        repository.copy(repositoryYamlText = Some("type: library\ntest-type: contract"))
      )
      result.repoType shouldBe RepoType.Library
      result.testType shouldBe Some(TestType.Contract)

    "use heuristics for MDTP and default prototype names" in:
      val result = GitRepository.fromGhRepository(
        repository.copy(
          repositoryYamlText = Some("description: example"),
          repoTypeHeuristics = heuristics.copy(prototypeInName = true)
        )
      )
      result.repoType shouldBe RepoType.Prototype
      result.prototypeName shouldBe Some(repository.name)

    "not infer an MDTP repository type for external organisations" in:
      val result = GitRepository.fromGhRepository(
        repository.copy(repositoryYamlText = Some("organisation: external\ntype: service"))
      )
      result.organisation shouldBe Some(Organisation.External("external"))
      result.repoType shouldBe RepoType.Other

  val now: Instant     = Instant.parse("2024-01-01T00:00:00Z")
  val yaml             = "# original manifest\ntype: service\nserviceNowMapping: example-mapping\n"
  val repoWithYamlText = GitRepository(
    name = "example",
    organisation = Some(Organisation.Mdtp),
    description = "example repository",
    url = "https://github.com/hmrc/example",
    createdDate = now,
    lastActiveDate = now,
    isArchived = false,
    defaultBranch = "main",
    serviceNowMapping = Some("example-mapping"),
    repositoryYamlText = Some(yaml),
    lastUpdated = now
    )

  "GitRepository.mongoFormat" should:
    "round-trip the service mapping and original repository YAML" in:
      val json = GitRepository.mongoFormat.writes(repoWithYamlText)

      (json \ "serviceNowMapping").as[String] shouldBe "example-mapping"
      (json \ "repositoryYamlText").as[String] shouldBe yaml
      GitRepository.mongoFormat.reads(json).get shouldBe repoWithYamlText

    "read existing documents without the mapping and YAML fields" in:
      val json = GitRepository.mongoFormat.writes(repoWithYamlText).as[JsObject] - "serviceNowMapping" - "repositoryYamlText"

      GitRepository.mongoFormat.reads(json).get shouldBe repoWithYamlText.copy(serviceNowMapping = None, repositoryYamlText = None)
