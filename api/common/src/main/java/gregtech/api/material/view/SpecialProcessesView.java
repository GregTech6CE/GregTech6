package gregtech.api.material.view;

import gregtech.api.material.DataKey;
import gregtech.api.material.process.SpecialProcessMethod;
import java.util.List;
import java.util.Optional;

/** Immutable special-process method declarations from the current material publication. */
public interface SpecialProcessesView {
    List<SpecialProcessMethod> methods();

    Optional<SpecialProcessMethod> find(DataKey id);
}
