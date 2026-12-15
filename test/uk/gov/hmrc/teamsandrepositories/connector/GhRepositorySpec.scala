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

package uk.gov.hmrc.teamsandrepositories.connector

import org.scalatest.matchers.should.Matchers
import org.scalatest.OptionValues
import org.scalatest.prop.TableDrivenPropertyChecks.forAll
import org.scalatest.prop.Tables.Table
import org.scalatest.wordspec.AnyWordSpec
import org.scalatestplus.mockito.MockitoSugar
import play.api.libs.json.{JsNull, JsValue, Json}
import uk.gov.hmrc.teamsandrepositories.config.GithubConfig
import uk.gov.hmrc.teamsandrepositories.connector.GhRepository.RepoTypeHeuristics
import uk.gov.hmrc.teamsandrepositories.model.{Organisation, RepoType, TestType}

import java.time.Instant

class GhRepositorySpec extends AnyWordSpec with Matchers with OptionValues with MockitoSugar:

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

  "ManifestDetails parsing" should:
    "return no mapping when the key is absent" in:
      ManifestDetails.parse("repo", "type: service").value.serviceNowMapping shouldBe None

    "retain the existing behavior for null and unexpected mapping types" in:
      val parsedUnexpected = ManifestDetails.parse("repo", "serviceNowMapping: 123")
      parsedUnexpected.value.serviceNowMapping.value shouldBe "123"

      val parsedYamlWithNull = ManifestDetails.parse("repo", "serviceNowMapping: null")
      parsedYamlWithNull.value.serviceNowMapping shouldBe None

    "return None for malformed YAML" in:
      ManifestDetails.parse("repo", "serviceNowMapping: [") shouldBe None

  "GhRepository.toGitRepository" should:
    "parse the mapping and preserve the original YAML" in:
      val yaml = "type: service\nserviceNowMapping: some-mapping\nowning-teams: [z-team, a-team]\n"
      val result = repository.copy(repositoryYamlText = Some(yaml)).toGitRepository

      result.organisation shouldBe Some(Organisation.Mdtp)
      result.serviceNowMapping shouldBe Some("some-mapping")
      result.repositoryYamlText shouldBe Some(yaml)
      result.owningTeams shouldBe Seq("a-team", "z-team")
      result.testType shouldBe Some(TestType.Acceptance)

    "retain fallback behavior for missing and malformed manifests" in:
      val cases = Table(
        ("caseName", "yaml"),
        ("missing manifest", None),
        ("malformed manifest", Some("serviceNowMapping: ["))
      )
      forAll(cases): (caseName, yaml) =>
        withClue(s"$caseName: "):
          val result = repository.copy(repositoryYamlText = yaml).toGitRepository
          result.organisation shouldBe None
          result.repoType shouldBe RepoType.Other
          result.serviceNowMapping shouldBe None
          result.repositoryYamlText shouldBe yaml
          result.testType shouldBe Some(TestType.Acceptance)

    "prefer manifest types over heuristics and inferred test types" in:
      val result = repository.copy(
        repositoryYamlText = Some("type: library\ntest-type: contract")
      ).toGitRepository
      result.repoType shouldBe RepoType.Library
      result.testType shouldBe Some(TestType.Contract)

    "use heuristics for mdtp and default prototype names" in:
      val result = repository.copy(
        repositoryYamlText = Some("description: example"),
        repoTypeHeuristics = heuristics.copy(prototypeInName = true)
      ).toGitRepository
      result.repoType shouldBe RepoType.Prototype
      result.prototypeName shouldBe Some(repository.name)

    "not infer an mdtp repository type for external organisations" in:
      val result = repository.copy(
        repositoryYamlText = Some("organisation: external\ntype: service")
      ).toGitRepository
      result.organisation shouldBe Some(Organisation.External("external"))
      result.repoType shouldBe RepoType.Other

  "GhRepository.reads" should:
    "read repository YAML text when present and handle missing or null blobs" in:
      val config = mock[GithubConfig]
      val baseJson = Json.obj(
        "name" -> "example",
        "url" -> "https://github.com/hmrc/example",
        "isFork" -> false,
        "createdAt" -> "2024-01-01T00:00:00Z",
        "isPrivate" -> false,
        "isArchived" -> false
      )
      val yaml = "serviceNowMapping: ABC1234567\n"
      val reads = GhRepository.reads(config)
      def withRepositoryYaml(blob: JsValue): JsValue =
        baseJson ++ Json.obj("repositoryYaml" -> blob)
      def decode(json: JsValue): GhRepository =
        json.as[GhRepository](reads)

      val decoded = decode(withRepositoryYaml(Json.obj("text" -> yaml)))
      decoded.repositoryYamlText shouldBe Some(yaml)
      decoded.toGitRepository.serviceNowMapping shouldBe Some("ABC1234567")
      decode(baseJson).repositoryYamlText shouldBe None
      decode(withRepositoryYaml(JsNull)).repositoryYamlText shouldBe None
      decode(withRepositoryYaml(Json.obj("text" -> JsNull))).repositoryYamlText shouldBe None
