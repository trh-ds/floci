package io.github.hectorvent.floci.services.cloudformation;

import com.fasterxml.jackson.databind.JsonNode;
import io.github.hectorvent.floci.services.cloudformation.model.StackResource;
import io.github.hectorvent.floci.services.cloudformation.provisioners.CfnResourceProvisioner;
import io.github.hectorvent.floci.services.cloudformation.provisioners.ProvisionContext;
import io.github.hectorvent.floci.services.cloudwatch.logs.CloudWatchLogsService;
import io.github.hectorvent.floci.services.ec2.Ec2Service;
import io.github.hectorvent.floci.services.sns.SnsService;
import org.junit.jupiter.api.Test;

import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.mock;

/**
 * The fixture wires provisioners from the services a test names.
 *
 * <p>This is what keeps a test honest across a migration. Before it, a test that named a service
 * and provisioned one of its types silently kept passing when that type moved into a provisioner:
 * the empty registry sent it to the dispatcher's stub arm, which reports CREATE_COMPLETE with a
 * synthetic physical id, so every assertion ran against a resource nothing had provisioned.
 */
class CfnProvisionerFixtureTest {

    /** Reaches the registry the same way the dispatcher does. */
    private static boolean serves(CfnProvisionerFixture.Builder builder, String type) {
        return builder.buildRegistry().forType(type).isPresent();
    }

    @Test
    void namingAServiceWiresItsProvisioner() {
        CfnProvisionerFixture.Builder fixture = CfnProvisionerFixture.builder()
                .logs(mock(CloudWatchLogsService.class));

        assertTrue(serves(fixture, "AWS::Logs::LogGroup"));
    }

    @Test
    void anUnnamedServiceIsNotWired() {
        CfnProvisionerFixture.Builder fixture = CfnProvisionerFixture.builder()
                .logs(mock(CloudWatchLogsService.class));

        assertFalse(serves(fixture, "AWS::SNS::Topic"),
                "a test that never named SNS should not get its provisioner");
    }

    /** One service can back several provisioners, as it does under CDI. */
    @Test
    void oneServiceCanWireSeveralProvisioners() {
        CfnProvisionerFixture.Builder fixture = CfnProvisionerFixture.builder()
                .ec2(mock(Ec2Service.class));

        for (String type : Set.of("AWS::EC2::VPC", "AWS::EC2::VPCEndpoint", "AWS::EC2::NetworkAcl",
                "AWS::EC2::LaunchTemplate", "AWS::EC2::SecurityGroupIngress")) {
            assertTrue(serves(fixture, type), type + " should be wired from Ec2Service");
        }
    }

    /** CDK::Metadata backs no service, so it is always available. */
    @Test
    void theServicelessProvisionerIsAlwaysWired() {
        assertTrue(serves(CfnProvisionerFixture.builder(), "AWS::CDK::Metadata"));
    }

    @Test
    void anExplicitProvisionerSetReplacesTheInferredOne() {
        CfnResourceProvisioner only = new CfnResourceProvisioner() {
            @Override
            public Set<String> resourceTypes() {
                return Set.of("AWS::Test::Only");
            }

            @Override
            public void provision(StackResource r, JsonNode props, ProvisionContext ctx) {
            }
        };

        CfnProvisionerFixture.Builder fixture = CfnProvisionerFixture.builder()
                .sns(mock(SnsService.class))
                .provisioners(only);

        assertTrue(serves(fixture, "AWS::Test::Only"));
        assertFalse(serves(fixture, "AWS::SNS::Topic"),
                "an explicit set replaces inference rather than adding to it");
    }
}
