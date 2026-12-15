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

import play.api.libs.json._
import uk.gov.hmrc.mongo.play.json.formats.MongoJavatimeFormats
import uk.gov.hmrc.teamsandrepositories.connector.{BranchProtection, GhRepository}

import java.time.Instant

case class GitRepository(
  name                : String,
  organisation        : Option[Organisation],
  description         : String,
  url                 : String,
  createdDate         : Instant,
  lastActiveDate      : Instant,
  endOfLifeDate       : Option[Instant]          = None,
  isPrivate           : Boolean                  = false,
  repoType            : RepoType                 = RepoType.Other,
  serviceType         : Option[ServiceType]      = None,
  testType            : Option[TestType]         = None,
  tags                : Option[Set[Tag]]         = None,
  digitalServiceName  : Option[String]           = None,
  owningTeams         : Seq[String]              = Nil,
  language            : Option[String]           = None,
  isArchived          : Boolean,
  defaultBranch       : String,
  branchProtection    : Option[BranchProtection] = None,
  isDeprecated        : Boolean                  = false,
  teamNames           : Seq[String]              = Nil,
  prototypeName       : Option[String]           = None,
  prototypeAutoPublish: Option[Boolean]          = None,
  serviceNowMapping   : Option[String]           = None,
  repositoryYamlText  : Option[String]           = None,
  lastUpdated         : Instant                  = Instant.now()
)

object GitRepository:
  private given Format[Organisation]     = Organisation.format
  private given Format[RepoType]         = RepoType.format
  private given Format[ServiceType]      = ServiceType.format
  private given Format[TestType]         = TestType.format
  private given Format[Tag]              = Tag.format
  private given Format[BranchProtection] = BranchProtection.format

  def fromGhRepository(ghRepository: GhRepository): GitRepository =
    val manifestDetails: ManifestDetails =
      ghRepository.repositoryYamlText
        .flatMap(ManifestDetails.parse(ghRepository.name, _))
        .getOrElse(
          ManifestDetails(
            organisation         = None,
            repoType             = None,
            serviceType          = None,
            testType             = None,
            tags                 = None,
            digitalServiceName   = None,
            description          = None,
            endOfLifeDate        = None,
            owningTeams          = Seq.empty,
            prototypeName        = None,
            prototypeAutoPublish = None,
            serviceNowMapping    = None
          )
        )

    val repoType: RepoType =
      if   manifestDetails.organisation == Some(Organisation.Mdtp)
      then manifestDetails.repoType.getOrElse(ghRepository.repoTypeHeuristics.inferredRepoType)
      else RepoType.Other

    val testType: Option[TestType] =
      manifestDetails
        .testType
        .orElse(ManifestDetails.deriveTestType(ghRepository.name))

    val prototypeName: Option[String] =
      Option.when(repoType == RepoType.Prototype)(
        manifestDetails
          .prototypeName
          .getOrElse(ghRepository.name) // default to repository name if not defined in repository.yaml
      )

    GitRepository(
      name                 = ghRepository.name,
      organisation         = manifestDetails.organisation,
      description          = manifestDetails.description.getOrElse(""),
      url                  = ghRepository.htmlUrl,
      createdDate          = ghRepository.createdDate,
      lastActiveDate       = ghRepository.pushedAt,
      endOfLifeDate        = manifestDetails.endOfLifeDate,
      isPrivate            = ghRepository.isPrivate,
      repoType             = repoType,
      serviceType          = manifestDetails.serviceType,
      testType             = testType,
      tags                 = manifestDetails.tags,
      digitalServiceName   = manifestDetails.digitalServiceName,
      owningTeams          = manifestDetails.owningTeams.sorted,
      language             = ghRepository.language,
      isArchived           = ghRepository.isArchived,
      defaultBranch        = ghRepository.defaultBranch,
      branchProtection     = ghRepository.branchProtection,
      isDeprecated         = manifestDetails.isDeprecated,
      prototypeName        = prototypeName,
      prototypeAutoPublish = manifestDetails.prototypeAutoPublish,
      serviceNowMapping    = manifestDetails.serviceNowMapping,
      repositoryYamlText   = ghRepository.repositoryYamlText
    )

  val apiFormat: Format[GitRepository] = Format(
    Json.reads[GitRepository], // over 22 fields
    (repo: GitRepository) =>
      val fullJson = Json.writes[GitRepository].writes(repo)
      fullJson.as[JsObject] - "lastUpdated"
  )

  val mongoFormat: Format[GitRepository] =
    given Format[Instant] = MongoJavatimeFormats.instantFormat
    Json.format[GitRepository] // over 22 fields
