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
import org.scalatest.wordspec.AnyWordSpec
import play.api.libs.json.JsObject

import java.time.Instant

class GitRepositoryFormatSpec extends AnyWordSpec with Matchers:

  private val now = Instant.parse("2024-01-01T00:00:00Z")
  private val yaml = "# original manifest\ntype: service\nserviceNowMapping: example-mapping\n"
  private val repo = GitRepository(
    name               = "example",
    organisation       = Some(Organisation.Mdtp),
    description        = "example repository",
    url                = "https://github.com/hmrc/example",
    createdDate        = now,
    lastActiveDate     = now,
    isArchived         = false,
    defaultBranch      = "main",
    serviceNowMapping  = Some("example-mapping"),
    repositoryYamlText = Some(yaml),
    lastUpdated        = now
  )

  "GitRepository.mongoFormat" should:
    "round-trip the service mapping and original repository YAML" in:
      val json = GitRepository.mongoFormat.writes(repo)

      (json \ "serviceNowMapping").as[String] shouldBe "example-mapping"
      (json \ "repositoryYamlText").as[String] shouldBe yaml
      GitRepository.mongoFormat.reads(json).get shouldBe repo

    "read existing documents without the mapping and YAML fields" in:
      val json = GitRepository.mongoFormat.writes(repo).as[JsObject] - "serviceNowMapping" - "repositoryYamlText"

      GitRepository.mongoFormat.reads(json).get shouldBe repo.copy(serviceNowMapping = None, repositoryYamlText = None)
