package di

import domain.Course
import domain.SupportedSite
import infrastructure.investigator.VideoInvestigator
import infrastructure.persistent.PlanFile
import infrastructure.session.SessionHost
import org.koin.core.parameter.parametersOf
import org.koin.dsl.module
import service.investigation.InvestigateManagerFactory
import service.investigation.InvestigateManagerFactoryImpl
import service.investigation.SiteInvestigatorImpl
import service.session.SessionsManager

val investigationModule = module {
    single<InvestigateManagerFactory> {
        val sessionsManager: SessionsManager = get()

        InvestigateManagerFactoryImpl(
            sessionsManager = sessionsManager,
            siteInvestigatorFactory = { sessionHost: SessionHost, videoInvestigator: VideoInvestigator, courses: Map<String, Course> ->
                SiteInvestigatorImpl(
                    sessionHost = sessionHost,
                    videoInvestigator = videoInvestigator,
                    courses = courses
                )
            },
            planFileFactory = { planName: String ->
                get<PlanFile> { parametersOf(planName) }
            }
        )
    }
}
