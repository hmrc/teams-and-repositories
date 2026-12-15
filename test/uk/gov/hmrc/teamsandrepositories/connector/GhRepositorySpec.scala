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
import org.scalatest.wordspec.AnyWordSpec
import org.scalatestplus.mockito.MockitoSugar
import play.api.libs.json.{JsNull, JsValue, Json}
import uk.gov.hmrc.teamsandrepositories.config.GithubConfig

class GhRepositorySpec extends AnyWordSpec with Matchers with MockitoSugar:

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
      val yaml = "someYamlKey: ABC1234567\n"
      val reads = GhRepository.reads(config)
      def withRepositoryYaml(blob: JsValue): JsValue =
        baseJson ++ Json.obj("repositoryYaml" -> blob)
      def decode(json: JsValue): GhRepository =
        json.as[GhRepository](reads)

      val decoded = decode(withRepositoryYaml(Json.obj("text" -> yaml)))
      decoded.repositoryYamlText shouldBe Some(yaml)
      decode(baseJson).repositoryYamlText shouldBe None
      decode(withRepositoryYaml(JsNull)).repositoryYamlText shouldBe None
      decode(withRepositoryYaml(Json.obj("text" -> JsNull))).repositoryYamlText shouldBe None
