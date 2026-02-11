package di

import domain.Course
import infrastructure.investigator.VideoInvestigator
import infrastructure.persistent.PlanFile
import infrastructure.player.VideoPlayer
import infrastructure.session.SessionHost
import org.koin.core.parameter.parametersOf
import org.koin.dsl.module
import service.execution.ExecuteManagerFactory
import service.execution.ExecuteManagerFactoryImpl
import service.execution.SiteExecutorImpl
import service.session.SessionsManager

val executionModule = module {
    single<ExecuteManagerFactory> {
        val sessionsManager: SessionsManager = get()

        ExecuteManagerFactoryImpl(
            sessionsManager = sessionsManager,
            siteExecutorFactory = { sessionHost: SessionHost, videoPlayer: VideoPlayer, videoInvestigator: VideoInvestigator, courses: Map<String, Course> ->
                SiteExecutorImpl(
                    sessionHost = sessionHost,
                    videoPlayer = videoPlayer,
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
