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

import play.api.Logger
import uk.gov.hmrc.teamsandrepositories.model.*
import uk.gov.hmrc.teamsandrepositories.util.Parser

import java.time.Instant
import java.util.Date
import scala.util.{Failure, Success}

case class ManifestDetails(
  organisation        : Option[Organisation],
  repoType            : Option[RepoType],
  serviceType         : Option[ServiceType],
  testType            : Option[TestType],
  tags                : Option[Set[Tag]],
  digitalServiceName  : Option[String],
  description         : Option[String],
  endOfLifeDate       : Option[Instant],
  owningTeams         : Seq[String],
  isDeprecated        : Boolean = false,
  prototypeName       : Option[String],
  prototypeAutoPublish: Option[Boolean],
  serviceNowMapping   : Option[String]
)

object ManifestDetails:
  import uk.gov.hmrc.teamsandrepositories.util.YamlMap

  private val logger = Logger("uk.gov.hmrc.teamsandrepositories.connector.GhRepository$ManifestDetails$")

  private def formatDigitalServiceName(name: String): String =
    name
      .split(" ").map(_.capitalize).mkString(" ")
      .split("-").map(_.capitalize).mkString("-")
      .trim

  def deriveTestType(repoName: String): Option[TestType] =
    repoName match
      case name if "(?i)(performance|perf)(-test(s)?)".r.findFirstIn(name).isDefined          => Some(TestType.Performance)
      case name if "(?i)(acceptance|ui|journey|api)(-test(s)?)".r.findFirstIn(name).isDefined => Some(TestType.Acceptance)
      case name if "(?i)(contract-test(s)?)".r.findFirstIn(name).isDefined                    => Some(TestType.Contract)
      case _ => None

  def parse(repoName: String, repositoryYaml: String): Option[ManifestDetails] =
    YamlMap.parse(repositoryYaml) match
      case Failure(exception) =>
        logger.warn(s"repository.yaml for $repoName is not valid YAML and could not be parsed. Parsing Exception: ${exception.getMessage}")
        None
      case Success(config) =>
        val manifestDetails = ManifestDetails(
          organisation         = Parser[Organisation].parse(config.get[String]("organisation").getOrElse(Organisation.Mdtp.asString)).toOption
        , repoType             = Parser[RepoType    ].parse(config.get[String]("type"        ).getOrElse("")).toOption
        , serviceType          = Parser[ServiceType ].parse(config.get[String]("service-type").getOrElse("")).toOption
        , testType             = Parser[TestType].parse(config.get[String]("test-type").getOrElse("")).toOption
        , tags                 = config.getArray("tags").map(_.flatMap(str => Parser[Tag].parse(str).toOption).toSet)
        , digitalServiceName   = config.get[String]("digital-service").map(formatDigitalServiceName)
        , description          = config.get[String]("description")
        , endOfLifeDate        = config.getAsOpt[Date]("end-of-life-date").map(_.toInstant)
        , owningTeams          = config.getArray("owning-teams").getOrElse(Nil)
        , isDeprecated         = config.get[Boolean]("deprecated").getOrElse(false)
        , prototypeName        = config.get[String]("prototype-name")
        , prototypeAutoPublish = config.get[Boolean]("prototype-auto-publish")
        , serviceNowMapping    = config.getAsStringOpt("serviceNowMapping")
        )
        Some(manifestDetails)
