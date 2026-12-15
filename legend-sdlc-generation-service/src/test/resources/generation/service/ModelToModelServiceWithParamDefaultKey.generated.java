package org.finos.service;

import org.eclipse.collections.api.factory.Lists;
import org.finos.legend.engine.language.pure.dsl.service.execution.AbstractServicePlanExecutor;
import org.finos.legend.engine.language.pure.dsl.service.execution.ServiceVariable;
import org.finos.legend.engine.plan.execution.result.Result;
import org.finos.legend.engine.plan.execution.stores.StoreExecutorConfiguration;
import org.finos.legend.engine.shared.core.url.StreamProvider;

import java.util.List;

public class ModelToModelServiceWithParamDefaultKey extends AbstractServicePlanExecutor
{
    private final org.finos.legend.engine.plan.execution.PlanExecutor planExecutor;
    private final java.util.concurrent.ConcurrentMap<java.lang.String, ModelToModelServiceWithParamDefaultKey> keyedExecutors = new java.util.concurrent.ConcurrentHashMap<>();
    private final boolean acceptsPositionalKey;

    public ModelToModelServiceWithParamDefaultKey()
    {
        this(org.finos.legend.engine.plan.execution.PlanExecutor.newPlanExecutorBuilder().isJavaCompilationAllowed(false).withAvailableStoreExecutors().build());
    }

    public ModelToModelServiceWithParamDefaultKey(StoreExecutorConfiguration... storeExecutorConfigurations)
    {
        this(org.finos.legend.engine.plan.execution.PlanExecutor.newPlanExecutorWithConfigurations(storeExecutorConfigurations));
    }

    private ModelToModelServiceWithParamDefaultKey(org.finos.legend.engine.plan.execution.PlanExecutor planExecutor)
    {
        super("service::ModelToModelServiceWithParamDefaultKey", "org/finos/legend/sdlc/generation/service/entities/service/ModelToModelServiceWithParamDefaultKey.json", planExecutor);
        this.planExecutor = planExecutor;
        this.acceptsPositionalKey = true;
    }

    private ModelToModelServiceWithParamDefaultKey(org.finos.legend.engine.protocol.pure.v1.model.executionPlan.ExecutionPlan plan, org.finos.legend.engine.plan.execution.PlanExecutor planExecutor)
    {
        super("service::ModelToModelServiceWithParamDefaultKey", plan, planExecutor);
        this.planExecutor = planExecutor;
        this.acceptsPositionalKey = false;
    }

    public Result execute(String var)
    {
        return this.execute(var, null);
    }

    public Result execute(String var, StreamProvider streamProvider)
    {
        return this.newExecutionBuilder(1)
                     .withStreamProvider(streamProvider)
                     .withParameter("var", var)
                     .execute();
    }

    public Result executeWithKey(java.lang.String executionKey, String var)
    {
        return this.executeWithKey(executionKey, var, null);
    }

    public Result executeWithKey(java.lang.String executionKey, String var, StreamProvider streamProvider)
    {
        return this.getKeyedExecutor(executionKey).execute(var, streamProvider);
    }

    public Result executeWithKey(java.lang.String key, org.finos.legend.engine.language.pure.dsl.service.execution.ServiceRunnerInput serviceRunnerInput, StreamProvider streamProvider)
    {
        ModelToModelServiceWithParamDefaultKey keyedExecutor = this.getKeyedExecutor(key);
        return (keyedExecutor == this) ? super.execute(serviceRunnerInput, streamProvider) : keyedExecutor.execute(withoutGraphFetchCaches(serviceRunnerInput), streamProvider);
    }

    public java.lang.String runWithKey(java.lang.String key, org.finos.legend.engine.language.pure.dsl.service.execution.ServiceRunnerInput serviceRunnerInput)
    {
        java.io.ByteArrayOutputStream outputStream = new java.io.ByteArrayOutputStream();
        this.runWithKey(key, serviceRunnerInput, null, outputStream);
        return outputStream.toString();
    }

    public void runWithKey(java.lang.String key, org.finos.legend.engine.language.pure.dsl.service.execution.ServiceRunnerInput serviceRunnerInput, java.io.OutputStream outputStream)
    {
        this.runWithKey(key, serviceRunnerInput, null, outputStream);
    }

    public void runWithKey(java.lang.String key, org.finos.legend.engine.language.pure.dsl.service.execution.ServiceRunnerInput serviceRunnerInput, StreamProvider streamProvider, java.io.OutputStream outputStream)
    {
        ModelToModelServiceWithParamDefaultKey keyedExecutor = this.getKeyedExecutor(key);
        if (keyedExecutor == this)
        {
            super.run(serviceRunnerInput, streamProvider, outputStream);
        }
        else
        {
            keyedExecutor.run(withoutGraphFetchCaches(serviceRunnerInput), streamProvider, outputStream);
        }
    }

    @Override
    public void run(org.finos.legend.engine.language.pure.dsl.service.execution.ServiceRunnerInput serviceRunnerInput, StreamProvider streamProvider, java.io.OutputStream outputStream)
    {
        if (this.hasPositionalKey(serviceRunnerInput))
        {
            this.runWithKey((java.lang.String) serviceRunnerInput.getArgs().get(0), withoutPositionalKey(serviceRunnerInput), streamProvider, outputStream);
        }
        else
        {
            super.run(serviceRunnerInput, streamProvider, outputStream);
        }
    }

    @Override
    public Result execute(org.finos.legend.engine.language.pure.dsl.service.execution.ServiceRunnerInput serviceRunnerInput, StreamProvider streamProvider)
    {
        if (this.hasPositionalKey(serviceRunnerInput))
        {
            return this.executeWithKey((java.lang.String) serviceRunnerInput.getArgs().get(0), withoutPositionalKey(serviceRunnerInput), streamProvider);
        }
        return super.execute(serviceRunnerInput, streamProvider);
    }

    private boolean hasPositionalKey(org.finos.legend.engine.language.pure.dsl.service.execution.ServiceRunnerInput serviceRunnerInput)
    {
        if (!this.acceptsPositionalKey || (serviceRunnerInput == null) || (serviceRunnerInput.getArgs().size() != 2))
        {
            return false;
        }
        java.lang.Object key = serviceRunnerInput.getArgs().get(0);
        return (key == null) || (key instanceof java.lang.String);
    }

    private static org.finos.legend.engine.language.pure.dsl.service.execution.ServiceRunnerInput withoutPositionalKey(org.finos.legend.engine.language.pure.dsl.service.execution.ServiceRunnerInput serviceRunnerInput)
    {
        java.util.List<java.lang.Object> args = serviceRunnerInput.getArgs();
        return copyOf(serviceRunnerInput, args.subList(1, args.size()), serviceRunnerInput.getOperationalContext());
    }

    private static org.finos.legend.engine.language.pure.dsl.service.execution.ServiceRunnerInput withoutGraphFetchCaches(org.finos.legend.engine.language.pure.dsl.service.execution.ServiceRunnerInput serviceRunnerInput)
    {
        return copyOf(serviceRunnerInput, serviceRunnerInput.getArgs(), org.finos.legend.engine.language.pure.dsl.service.execution.OperationalContext.newInstance());
    }

    private static org.finos.legend.engine.language.pure.dsl.service.execution.ServiceRunnerInput copyOf(org.finos.legend.engine.language.pure.dsl.service.execution.ServiceRunnerInput serviceRunnerInput, java.util.List<java.lang.Object> args, org.finos.legend.engine.language.pure.dsl.service.execution.OperationalContext operationalContext)
    {
        return org.finos.legend.engine.language.pure.dsl.service.execution.ServiceRunnerInput.newInstance()
                .withArgs(args)
                .withIdentity(serviceRunnerInput.getIdentity())
                .withOperationalContext(operationalContext)
                .withSerializationFormat(serviceRunnerInput.getSerializationFormat());
    }

    private ModelToModelServiceWithParamDefaultKey getKeyedExecutor(java.lang.String key)
    {
        if ((key == null) || key.isEmpty() || "primary".equals(key))
        {
            return this;
        }
        ModelToModelServiceWithParamDefaultKey keyedExecutor = this.keyedExecutors.get(key);
        return (keyedExecutor == null) ? this.keyedExecutors.computeIfAbsent(key, this::newKeyedExecutor) : keyedExecutor;
    }

    private ModelToModelServiceWithParamDefaultKey newKeyedExecutor(java.lang.String key)
    {
        return new ModelToModelServiceWithParamDefaultKey(readPlanFromResource(getClass().getClassLoader(), getKeyedPlanResourceName(key)), this.planExecutor);
    }

    private static java.lang.String getKeyedPlanResourceName(java.lang.String key)
    {
        switch (key)
        {
            case "secondary":
                return "org/finos/legend/sdlc/generation/service/entities/service/ModelToModelServiceWithParamDefaultKey.key1.json";
            default:
                throw new java.lang.IllegalArgumentException("No plan exists for key: " + key + ". Available keys are : primary, secondary.");
        }
    }

    @Override
    public final List<ServiceVariable> getServiceVariables()
    {
        return Lists.mutable.of(
            this.newServiceVariable("var", String.class, 1, 1)
        );
    }
}