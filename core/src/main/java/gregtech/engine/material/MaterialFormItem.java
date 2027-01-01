package gregtech.engine.material;

/** Native declarations are read during registration and early model construction only. */
public interface MaterialFormItem {
    FormIdentity declaredForm();
}
