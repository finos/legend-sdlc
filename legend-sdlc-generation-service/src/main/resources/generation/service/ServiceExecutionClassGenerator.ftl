<#--
Copyright 2022 Goldman Sachs

Licensed under the Apache License, Version 2.0 (the "License");
you may not use this file except in compliance with the License.
You may obtain a copy of the License at

    http://www.apache.org/licenses/LICENSE-2.0

Unless required by applicable law or agreed to in writing, software
distributed under the License is distributed on an "AS IS" BASIS,
WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied.
See the License for the specific language governing permissions and
limitations under the License.
-->
package ${packageName};

import org.eclipse.collections.api.factory.Lists;
import org.finos.legend.engine.language.pure.dsl.service.execution.AbstractServicePlanExecutor;
import org.finos.legend.engine.language.pure.dsl.service.execution.ServiceVariable;
import org.finos.legend.engine.plan.execution.result.Result;
import org.finos.legend.engine.plan.execution.stores.StoreExecutorConfiguration;
import org.finos.legend.engine.shared.core.url.StreamProvider;

${imports?map(import->"import ${import};")?join("\n", "", "\n")}
public class ${className} extends AbstractServicePlanExecutor
{
<#if defaultKey??>
    private final org.finos.legend.engine.plan.execution.PlanExecutor planExecutor;
    private final java.util.concurrent.ConcurrentMap<java.lang.String, ${className}> keyedExecutors = new java.util.concurrent.ConcurrentHashMap<>();
    private final boolean acceptsPositionalKey;

    public ${className}()
    {
        this(org.finos.legend.engine.plan.execution.PlanExecutor.newPlanExecutorBuilder().isJavaCompilationAllowed(false).withAvailableStoreExecutors().build());
    }

    public ${className}(StoreExecutorConfiguration... storeExecutorConfigurations)
    {
        this(org.finos.legend.engine.plan.execution.PlanExecutor.newPlanExecutorWithConfigurations(storeExecutorConfigurations));
    }

    private ${className}(org.finos.legend.engine.plan.execution.PlanExecutor planExecutor)
    {
        super("${service.path}", "${planResourceName}", planExecutor);
        this.planExecutor = planExecutor;
        this.acceptsPositionalKey = true;
    }

    private ${className}(org.finos.legend.engine.protocol.pure.v1.model.executionPlan.ExecutionPlan plan, org.finos.legend.engine.plan.execution.PlanExecutor planExecutor)
    {
        super("${service.path}", plan, planExecutor);
        this.planExecutor = planExecutor;
        this.acceptsPositionalKey = false;
    }
<#else>
    public ${service.name}()
    {
        super("${service.path}", "${planResourceName}", false);
    }

    public ${service.name}(StoreExecutorConfiguration... storeExecutorConfigurations)
    {
        super("${service.path}", "${planResourceName}", storeExecutorConfigurations);
    }
</#if>

    public Result execute(${executionParameters?map(param->param.javaSignature)?join(", ")})
    {
        return this.execute(${executionParameters?map(param->param.javaParamName)?join(", ", "", ", ")}null);
    }

    public Result execute(${executionParameters?map(param->param.javaSignature)?join(", ", "", ", ")}StreamProvider ${streamProviderParameterName})
    {
        return this.newExecutionBuilder(${executionParameters?size})
                     .withStreamProvider(${streamProviderParameterName})
    <#list executionParameters as param>
                     .withParameter("${param.legendParamName}", ${param.javaParamName})
    </#list>
                     .execute();
    }
<#if defaultKey??>

    public Result executeWithKey(java.lang.String ${executionKeyName}<#list executionParameters as param>, ${param.javaSignature}</#list>)
    {
        return this.executeWithKey(${executionKeyName}, ${executionParameters?map(param->param.javaParamName)?join(", ", "", ", ")}null);
    }

    public Result executeWithKey(java.lang.String ${executionKeyName}, ${executionParameters?map(param->param.javaSignature)?join(", ", "", ", ")}StreamProvider ${streamProviderParameterName})
    {
        return this.getKeyedExecutor(${executionKeyName}).execute(${executionParameters?map(param->param.javaParamName)?join(", ", "", ", ")}${streamProviderParameterName});
    }

    public Result executeWithKey(java.lang.String key, org.finos.legend.engine.language.pure.dsl.service.execution.ServiceRunnerInput serviceRunnerInput, StreamProvider streamProvider)
    {
        ${className} keyedExecutor = this.getKeyedExecutor(key);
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
        ${className} keyedExecutor = this.getKeyedExecutor(key);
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
        if (!this.acceptsPositionalKey || (serviceRunnerInput == null) || (serviceRunnerInput.getArgs().size() != ${executionParameters?size + 1}))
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

    private ${className} getKeyedExecutor(java.lang.String key)
    {
        if ((key == null) || key.isEmpty() || "${defaultKey?j_string}".equals(key))
        {
            return this;
        }
        ${className} keyedExecutor = this.keyedExecutors.get(key);
        return (keyedExecutor == null) ? this.keyedExecutors.computeIfAbsent(key, this::newKeyedExecutor) : keyedExecutor;
    }

    private ${className} newKeyedExecutor(java.lang.String key)
    {
        return new ${className}(readPlanFromResource(getClass().getClassLoader(), getKeyedPlanResourceName(key)), this.planExecutor);
    }

    private static java.lang.String getKeyedPlanResourceName(java.lang.String key)
    {
        switch (key)
        {
    <#list keyedPlans as keyedPlan>
            case "${keyedPlan.key?j_string}":
                return "${planResourceName?remove_ending(".json")}${keyedPlan.resourceSuffix}.json";
    </#list>
            default:
                throw new java.lang.IllegalArgumentException("No plan exists for key: " + key + ". Available keys are : ${availableKeys?j_string}.");
        }
    }
</#if>

    @Override
    public final List<ServiceVariable> getServiceVariables()
    {
    <#if executionParameters?size != 0>
        return Lists.mutable.of(${executionParameters?map(param-> "\n            this.newServiceVariable(\"${param.legendParamName}\", ${param.serviceParameterType}.class, ${param.multiplicity.lowerBound}, ${param.multiplicity.upperBound!'null'})")?join(",", ");", "\n        );")}
    <#else>
        return Lists.mutable.empty();
    </#if>
    }
}