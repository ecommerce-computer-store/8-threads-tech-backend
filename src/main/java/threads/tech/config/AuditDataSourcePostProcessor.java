package threads.tech.config;

import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.BeansException;
import org.springframework.beans.factory.config.BeanPostProcessor;
import org.springframework.jdbc.datasource.DelegatingDataSource;
import org.springframework.stereotype.Component;
import threads.tech.service.audit.AuditActorContext;

import javax.sql.DataSource;
import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.SQLException;
import java.sql.Types;

@Slf4j
@Component
public class AuditDataSourcePostProcessor implements BeanPostProcessor {

    @Override
    public Object postProcessAfterInitialization(Object bean, String beanName) throws BeansException {
        if (bean instanceof DataSource dataSource && !(bean instanceof AuditAwareDataSource)) {
            return new AuditAwareDataSource(dataSource);
        }
        return bean;
    }

    private static class AuditAwareDataSource extends DelegatingDataSource {

        AuditAwareDataSource(DataSource targetDataSource) {
            super(targetDataSource);
        }

        @Override
        public Connection getConnection() throws SQLException {
            Connection conn = super.getConnection();
            applyAuditContext(conn);
            return conn;
        }

        @Override
        public Connection getConnection(String username, String password) throws SQLException {
            Connection conn = super.getConnection(username, password);
            applyAuditContext(conn);
            return conn;
        }

        private void applyAuditContext(Connection conn) {
            AuditActorContext.AuditActor actor = AuditActorContext.get();
            try (PreparedStatement ps = conn.prepareStatement(
                    "SET @audit_user_id = ?, @audit_actor_email = ?, @audit_actor_name = ?, @audit_actor_role = ?")) {
                if (actor != null) {
                    if (actor.userId() != null) {
                        ps.setLong(1, actor.userId());
                    } else {
                        ps.setNull(1, Types.BIGINT);
                    }
                    ps.setString(2, actor.email());
                    ps.setString(3, actor.fullName());
                    ps.setString(4, actor.role());
                } else {
                    ps.setNull(1, Types.BIGINT);
                    ps.setNull(2, Types.VARCHAR);
                    ps.setNull(3, Types.VARCHAR);
                    ps.setNull(4, Types.VARCHAR);
                }
                ps.execute();
            } catch (SQLException ex) {
                log.debug("Không thể gán biến phiên audit cho kết nối DB: {}", ex.getMessage());
            }
        }
    }
}
