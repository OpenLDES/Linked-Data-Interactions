package ldes.client.treenodesupplier;

import org.openldes.ldi.VersionMaterialiser;
import ldes.client.treenodesupplier.domain.valueobject.SuppliedMember;
import ldes.client.treenodesupplier.membersuppliers.MemberSupplier;
import ldes.client.treenodesupplier.membersuppliers.VersionMaterialisedMemberSupplier;
import org.apache.jena.rdf.model.Model;
import org.apache.jena.query.Dataset;
import org.apache.jena.riot.Lang;
import org.openldes.ldi.types.DatasetBridge;
import org.apache.jena.riot.RDFParser;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class VersionMaterialisedMemberSupplierTest {

    @Mock
    private MemberSupplier memberSupplier;
    
    @Mock
    private VersionMaterialiser versionMaterialiser;
    
    @InjectMocks
    private VersionMaterialisedMemberSupplier versionMaterialisedMemberSupplier;

    @Test
    void when_GetIsCalled_then_TheWrappedMemberSupplierIsCalledAndTheResultIsMaterialized() {
        Model versionMember = RDFParser.source("__files/ldes-member-versioned.ttl").toModel();
        Model stateMember = RDFParser.source("__files/ldes-member-unversioned.ttl").toModel();

        Dataset versionDataset = DatasetBridge.toDataset(versionMember);
        when(memberSupplier.get()).thenReturn(new SuppliedMember("id", versionDataset));
        when(versionMaterialiser.transform(versionDataset)).thenReturn(DatasetBridge.toDataset(stateMember));

        SuppliedMember suppliedMember = versionMaterialisedMemberSupplier.get();
        
        assertThat(suppliedMember.getModel().isIsomorphicWith(stateMember)).isTrue();
    }

    @Test
    void materialisationPreservesTheMemberDatasetAndIdentifier() {
        Dataset versionDataset = RDFParser.fromString("""
                <http://ex/v1> <http://purl.org/dc/terms/isVersionOf> <http://ex/entity> .
                <http://ex/v1> { <http://ex/item> <http://ex/title> "payload" . }
                """, Lang.TRIG).toDataset();
        when(memberSupplier.get()).thenReturn(new SuppliedMember("http://ex/v1", versionDataset));
        VersionMaterialiser materialiser = new VersionMaterialiser(
                versionDataset.getDefaultModel().createProperty("http://purl.org/dc/terms/isVersionOf"), true);

        SuppliedMember result = new VersionMaterialisedMemberSupplier(memberSupplier, materialiser).get();

        assertThat(result.getId()).isEqualTo("http://ex/v1");
        assertThat(result.getDataset().getNamedModel("http://ex/entity").size()).isEqualTo(1);
        assertThat(result.getDataset().getDefaultModel().isEmpty()).isTrue();
    }

    @Test
    void when_DestroyStateIsCalled_then_TheWrappedMemberSupplierIsCalled() {
        versionMaterialisedMemberSupplier.destroyState();

        verify(memberSupplier).destroyState();
    }

}
