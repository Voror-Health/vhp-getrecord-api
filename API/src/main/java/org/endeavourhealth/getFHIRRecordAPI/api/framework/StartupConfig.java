package org.endeavourhealth.getFHIRRecordAPI.api.framework;

import com.mysql.cj.jdbc.AbandonedConnectionCleanupThread;
import jakarta.servlet.ServletContextEvent;
import jakarta.servlet.ServletContextListener;
import org.endeavourhealth.common.config.ConfigManager;
import org.endeavourhealth.common.config.ConfigManagerException;
import org.endeavourhealth.common.utility.MetricsHelper;
import org.endeavourhealth.core.database.dal.usermanager.caching.CacheManager;
import org.endeavourhealth.core.database.rdbms.ConnectionManager;
import org.endeavourhealth.getFHIRRecordAPI.api.datasteward.DataStewardClient;
import org.endeavourhealth.getFHIRRecordAPI.api.datasteward.DataStewardConfig;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.sql.Driver;
import java.sql.DriverManager;
import java.sql.SQLException;
import java.util.Enumeration;

/**
 * Jakarta port of {@code org.endeavourhealth.coreui.framework.StartupConfig} (common/api), plus the DataSteward
 * client set-up used for the user access and project lookups (copied from vhp-messaging-api).
 */
public final class StartupConfig implements ServletContextListener {
    private static final Logger LOG = LoggerFactory.getLogger(StartupConfig.class);

    @Override
    public void contextInitialized(ServletContextEvent contextEvent) {
        LOG.trace("Attempt to get config id from context");
        String configId = contextEvent.getServletContext().getInitParameter("app_id");
        if (configId == null || configId.isEmpty()) {
            LOG.warn("Application id (app_id) not set in context file (web.xml), reverting to 'default'");
            configId = "default";
        }

        LOG.trace("Initializing configuration manager for app ID [" + configId + "]");
        try {
            ConfigManager.Initialize(configId);
        } catch (ConfigManagerException e) {
            LOG.error(e.getMessage());
        }
        LOG.trace("Configuration manager initialized");

        //now we've set our app name, we can start our heartbeat reporting to Graphite
        MetricsHelper.startHeartbeat();
        LOG.trace("Heartbeat metric started");

        initialiseDataSteward();
    }

    /**
     * Which users may call the API, and which projects' databases and publishers they may read, come from the
     * vhp-datasteward API. A missing or bad config does not stop the app starting, but every request is then
     * refused (503) until it is fixed.
     */
    private static void initialiseDataSteward() {
        try {
            DataStewardConfig config = DataStewardConfig.fromConfigManager();
            DataStewardClient.initialise(DataStewardClient.create(config));
            LOG.info("DataSteward user access lookups enabled: {}", config);
        } catch (Exception ex) {
            LOG.error("Failed to initialise DataSteward client - every request will be refused until the 'datasteward' config is fixed", ex);
        }
    }

    @Override
    public void contextDestroyed(ServletContextEvent contextEvent) {
        LOG.trace("Shutting down...");

        DataStewardClient.shutdown();
        cleanupConnectionManager();
        cleanupJDBCDrivers();
        cleanupCacheService();

        // Cleanup logback last
        cleanupConfigManagerLogback();

        // Only use console from this point
        System.out.println("...Shutdown done.");
    }

    private void cleanupConnectionManager() {
        LOG.trace("Shutting down connection manager...");
        ConnectionManager.shutdown();
        LOG.trace("Connection manager shutdown done...");
    }

    private void cleanupCacheService() {
        LOG.trace("Shutting down cache service...");
        CacheManager.stopScheduler();
        LOG.trace("cache service shutdown done...");
    }

    private void cleanupJDBCDrivers() {
        LOG.trace("Cleaning up JDBC drivers...");

        LOG.info("Calling MySQL AbandonedConnectionCleanupThread shutdown");
        AbandonedConnectionCleanupThread.checkedShutdown();

        ClassLoader cl = Thread.currentThread().getContextClassLoader();

        Enumeration<Driver> drivers = DriverManager.getDrivers();
        while (drivers.hasMoreElements()) {
            Driver driver = drivers.nextElement();

            if (driver.getClass().getClassLoader() == cl) {

                try {
                    LOG.info("Deregistering JDBC driver {}", driver);
                    DriverManager.deregisterDriver(driver);

                } catch (SQLException ex) {
                    LOG.error("Error deregistering JDBC driver {}", driver, ex);
                }

            } else {
                LOG.trace("Not deregistering JDBC driver {} as it does not belong to this webapp's ClassLoader", driver);
            }
        }
    }

    private void cleanupConfigManagerLogback() {
        System.out.println("Cleaning up ConfigManager/Logback...");
        ConfigManager.shutdownLogback();
        System.out.println("ConfigManager/Logback cleanup done.");
    }
}
