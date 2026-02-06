package di

import domain.SupportedSite
import infrastructure.persistent.JsonPlanFile
import infrastructure.persistent.PlanFile
import infrastructure.session.SessionHost
import org.koin.core.parameter.parametersOf
import org.koin.dsl.module
import service.plan.PlanCreationManagerFactory
import service.plan.PlanCreationManagerFactoryImpl
import service.plan.PlansManager
import service.plan.PlansManagerImpl
import service.plan.SitePlanCreatorImpl
import service.session.SessionsManager

val planModule = module {
    factory<PlanFile> { (planName: String) ->
        JsonPlanFile(planName)
    }

    single<PlansManager> {
        PlansManagerImpl(
            planFileFactory = { planName: String ->
                get<PlanFile> { parametersOf(planName) }
            }
        )
    }

    single<PlanCreationManagerFactory> {
        val sessionsManager: SessionsManager = get()

        PlanCreationManagerFactoryImpl(
            sessionsManager = sessionsManager,
            sitePlanCreatorFactory = { siteName: String, sessionHost: SessionHost ->
                val site = SupportedSite.fromName(siteName)!!
                SitePlanCreatorImpl(
                    siteName = siteName,
                    sessionHost = sessionHost,
                    courseFetcher = site.courseFetcherFactory(),
                    videoFetcher = site.videoFetcherFactory()
                )
            },
            planFileFactory = { planName: String ->
                get<PlanFile> { parametersOf(planName) }
            }
        )
    }
}
