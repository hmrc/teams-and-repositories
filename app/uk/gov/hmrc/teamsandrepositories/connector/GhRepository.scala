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

import play.api.libs.functional.syntax.*
import play.api.libs.json.*
import uk.gov.hmrc.teamsandrepositories.config.GithubConfig
import uk.gov.hmrc.teamsandrepositories.connector.GhRepository.RepoTypeHeuristics
import uk.gov.hmrc.teamsandrepositories.model.*

import java.time.Instant

case class GhRepository(
  name              : String,
  htmlUrl           : String,
  fork              : Boolean,
  createdDate       : Instant,
  pushedAt          : Instant,
  isPrivate         : Boolean,
  language          : Option[String],
  isArchived        : Boolean,
  defaultBranch     : String,
  branchProtection  : Option[BranchProtection],
  repositoryYamlText: Option[String],
  repoTypeHeuristics: RepoTypeHeuristics
)

object GhRepository:

  case class RepoTypeHeuristics(
    prototypeInName    : Boolean,
    testsInName        : Boolean,
    hasApplicationConf : Boolean,
    hasDeployProperties: Boolean,
    hasProcfile        : Boolean,
    hasSrcMainScala    : Boolean,
    hasSrcMainJava     : Boolean,
    hasPomXml          : Boolean,
    hasTags            : Boolean
  ):

    def inferredRepoType: RepoType =
      if prototypeInName then
        RepoType.Prototype
      else if testsInName then
        RepoType.Test
      else if hasApplicationConf || hasDeployProperties || hasProcfile then
        RepoType.Service
      else if (hasSrcMainScala || hasSrcMainJava) && hasTags then
        RepoType.Library
      else
        RepoType.Other

  object RepoTypeHeuristics:
    val reads: Reads[RepoTypeHeuristics] =
      ( (__ \ "name"                      ).read[String].map(_.endsWith("-prototype"))
      ~ (__ \ "name"                      ).read[String].map(name => name.endsWith("-tests") || name.endsWith("-test"))
      ~ (__ \ "hasApplicationConf" \ "id" ).readNullable[String].map(_.isDefined)
      ~ (__ \ "hasDeployProperties" \ "id").readNullable[String].map(_.isDefined)
      ~ (__ \ "hasProcfile" \ "id"        ).readNullable[String].map(_.isDefined)
      ~ (__ \ "hasSrcMainScala" \ "id"    ).readNullable[String].map(_.isDefined)
      ~ (__ \ "hasSrcMainJava" \ "id"     ).readNullable[String].map(_.isDefined)
      ~ (__ \ "hasPomXml" \ "id"          ).readNullable[String].map(_.isDefined)
      ~ (__ \ "tags" \ "totalCount"       ).readNullable[Int].map(_.exists(_ > 0))
      )(apply _)

  def reads(gitHubConfig: GithubConfig): Reads[GhRepository] =
    ( (__ \ "name"                                            ).read[String]
    ~ (__ \ "url"                                             ).read[String]
    ~ (__ \ "isFork"                                          ).read[Boolean]
    ~ (__ \ "createdAt"                                       ).read[Instant]
    ~ (__ \ "lastFiveCommits" \ "target" \ "history" \ "nodes").read[List[JsObject]].map { commits =>
      commits
        .filterNot: commit =>
          val authorEmail = (commit \ "author" \ "email").asOpt[String]
          authorEmail.exists(gitHubConfig.excludedUsers.contains)
        .map(commit => (commit \ "committedDate").as[Instant])
        .headOption.getOrElse(Instant.MIN)
      }.orElse(Reads.pure(Instant.MIN))
    ~ (__ \ "isPrivate"                                       ).read[Boolean]
    ~ (__ \ "primaryLanguage" \ "name"                        ).readNullable[String]
    ~ (__ \ "isArchived"                                      ).read[Boolean]
    ~ (__ \ "defaultBranchRef" \ "name"                       ).readWithDefault("main")
    ~ (__ \ "defaultBranchRef" \ "branchProtectionRule"       ).readNullable(BranchProtection.format)
    ~ (__ \ "repositoryYaml" \ "text"                         ).readNullable[String]
    ~ RepoTypeHeuristics.reads
    )(apply _)
