// Copyright 2021 Goldman Sachs
//
// Licensed under the Apache License, Version 2.0 (the "License");
// you may not use this file except in compliance with the License.
// You may obtain a copy of the License at
//
//      http://www.apache.org/licenses/LICENSE-2.0
//
// Unless required by applicable law or agreed to in writing, software
// distributed under the License is distributed on an "AS IS" BASIS,
// WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied.
// See the License for the specific language governing permissions and
// limitations under the License.

package org.finos.legend.sdlc.generation.service;

import org.eclipse.collections.api.factory.Lists;
import org.eclipse.collections.api.factory.Sets;
import org.eclipse.collections.api.list.ImmutableList;
import org.eclipse.collections.api.list.ListIterable;
import org.eclipse.collections.api.list.MutableList;
import org.eclipse.collections.api.set.MutableSet;
import org.eclipse.collections.impl.utility.ListIterate;
import org.finos.legend.engine.plan.platform.java.JavaSourceHelper;
import org.finos.legend.engine.protocol.functionJar.metamodel.FunctionJar;
import org.finos.legend.engine.protocol.pure.m3.multiplicity.Multiplicity;
import org.finos.legend.engine.protocol.pure.m3.valuespecification.Variable;
import org.finos.legend.engine.protocol.pure.m3.valuespecification.constant.PackageableType;
import org.finos.legend.engine.protocol.pure.v1.model.context.PureModelContextData;
import org.finos.legend.engine.protocol.pure.v1.model.packageableElement.service.Execution;
import org.finos.legend.engine.protocol.pure.v1.model.packageableElement.service.PureExecution;
import org.finos.legend.engine.protocol.pure.v1.model.packageableElement.service.PureMultiExecution;
import org.finos.legend.engine.protocol.pure.v1.model.packageableElement.service.Service;
import org.finos.legend.sdlc.generation.GeneratorTemplate;
import org.finos.legend.sdlc.tools.entity.EntityPaths;

import java.io.InputStream;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.ZonedDateTime;
import java.time.temporal.Temporal;
import java.util.List;

class ServiceExecutionClassGenerator extends AbstractServiceExecutionClassGenerator
{
    private static final String SERVICE_PARAM = "service";
    private static final String PLAN_RESOURCE_NAME_PARAM = "planResourceName";
    private static final String STREAM_PROVIDER_PARAMETER_NAME_PARAM = "streamProviderParameterName";
    private static final String IMPORTS_PARAM = "imports";
    private static final String EXEC_PARAMS_PARAM = "executionParameters";
    private static final String DEFAULT_KEY_PARAM = "defaultKey";
    private static final String EXEC_KEY_NAME_PARAM = "executionKeyName";
    private static final String KEYED_PLANS_PARAM = "keyedPlans";
    private static final String AVAILABLE_KEYS_PARAM = "availableKeys";

    private static final ImmutableList<String> PREFERRED_STREAM_PROVIDER_PARAMETER_NAMES = Lists.immutable.with("streamProvider", "inputStreamProvider");

    private ServiceExecutionClassGenerator(String packagePrefix)
    {
        super(GeneratorTemplate.fromResource("generation/service/ServiceExecutionClassGenerator.ftl"), packagePrefix);
    }

    public ServiceExecutionClassGenerator withPlanResourceName(String name)
    {
        setParameter(PLAN_RESOURCE_NAME_PARAM, name);
        return this;
    }

    public ServiceExecutionClassGenerator withService(Service service)
    {
        setPackageName(getJavaPackageName(service._package));
        setClassName(getJavaClassName(service.name));
        setParameter(SERVICE_PARAM, service);
        PureExecution execution = getPureExecution(service);
        PureMultiExecution multiExecution = getKeyedMultiExecution(execution);
        MutableSet<String> javaParameterNames = Sets.mutable.empty();
        if ((multiExecution != null) && (multiExecution.defaultKey == null))
        {
            ExecutionParameter executionKey = newExecutionKeyParameter(multiExecution, Multiplicity.PURE_ONE, javaParameterNames);
            setExecutionParameters(Lists.mutable.with(executionKey).withAll(getParameters(execution.func.parameters, javaParameterNames)), null, javaParameterNames);
        }
        else
        {
            setExecutionParameters(getParameters(execution.func.parameters, javaParameterNames), multiExecution, javaParameterNames);
        }
        return this;
    }

    public ServiceExecutionClassGenerator withFunctionJar(FunctionJar functionJar, PureModelContextData pureModelContextData)
    {
        setPackageName(getJavaPackageName(functionJar._package));
        setClassName(getJavaClassName(functionJar.name));
        setParameter(SERVICE_PARAM, functionJar);
        MutableSet<String> javaParameterNames = Sets.mutable.empty();
        setExecutionParameters(getParameters(ServiceExecutionGenerator.getFunctionJarParameters(functionJar, pureModelContextData), javaParameterNames), null, javaParameterNames);
        return this;
    }

    private void setExecutionParameters(MutableList<ExecutionParameter> executionParameters, PureMultiExecution defaultKeyExecution, MutableSet<String> javaParameterNames)
    {
        String streamProviderParameterName = getStreamProviderParameterName(executionParameters);
        setParameter(STREAM_PROVIDER_PARAMETER_NAME_PARAM, streamProviderParameterName);
        setParameter(EXEC_PARAMS_PARAM, executionParameters);
        setParameter(IMPORTS_PARAM, getImports(executionParameters));
        if (defaultKeyExecution == null)
        {
            setParameter(DEFAULT_KEY_PARAM, null);
            setParameter(EXEC_KEY_NAME_PARAM, null);
            setParameter(KEYED_PLANS_PARAM, null);
            setParameter(AVAILABLE_KEYS_PARAM, null);
        }
        else
        {
            javaParameterNames.add(streamProviderParameterName);
            setParameter(DEFAULT_KEY_PARAM, defaultKeyExecution.defaultKey);
            setParameter(EXEC_KEY_NAME_PARAM, newExecutionKeyParameter(defaultKeyExecution, Multiplicity.ZERO_ONE, javaParameterNames).getJavaParamName());
            setParameter(KEYED_PLANS_PARAM, getKeyedPlans(defaultKeyExecution));
            setParameter(AVAILABLE_KEYS_PARAM, ListIterate.collect(defaultKeyExecution.executionParameters, p -> p.key).sortThis().makeString(", "));
        }
    }

    private MutableList<String> getImports(MutableList<ExecutionParameter> executionParameters)
    {
        // TODO add imports for non-primitives when possible
        MutableSet<Class<?>> imports = executionParameters.collect(p -> getVariableJavaClass(p.variable, false), Sets.mutable.with(List.class));
        imports.remove(null);
        imports.removeIf(c -> "java.lang".equals(c.getPackage().getName()));
        return imports.collect(Class::getName, Lists.mutable.ofInitialCapacity(imports.size())).sortThis();
    }

    private static PureExecution getPureExecution(Service service)
    {
        Execution execution = service.execution;
        if (!(execution instanceof PureExecution))
        {
            throw new IllegalArgumentException("Only services with Pure executions are supported: " + service.getPath());
        }
        return (PureExecution) execution;
    }

    static PureMultiExecution getDefaultKeyMultiExecution(Service service)
    {
        PureMultiExecution multiExecution = getKeyedMultiExecution(getPureExecution(service));
        return ((multiExecution != null) && (multiExecution.defaultKey != null)) ? multiExecution : null;
    }

    static MutableList<KeyedPlan> getKeyedPlans(PureMultiExecution defaultKeyExecution)
    {
        MutableList<KeyedPlan> keyedPlans = Lists.mutable.empty();
        ListIterate.forEachWithIndex(defaultKeyExecution.executionParameters, (parameter, i) ->
        {
            if (!defaultKeyExecution.defaultKey.equals(parameter.key))
            {
                keyedPlans.add(new KeyedPlan(parameter.key, ".key" + i));
            }
        });
        return keyedPlans;
    }

    private static PureMultiExecution getKeyedMultiExecution(PureExecution execution)
    {
        if (execution instanceof PureMultiExecution)
        {
            PureMultiExecution multiExec = (PureMultiExecution) execution;
            if ((multiExec.executionParameters != null) && !multiExec.executionParameters.isEmpty())
            {
                return multiExec;
            }
        }
        return null;
    }

    private MutableList<ExecutionParameter> getParameters(List<Variable> legendParameters, MutableSet<String> javaParameterNames)
    {
        return ListIterate.collect(legendParameters, p -> newExecutionParameter(p, javaParameterNames));
    }

    private ExecutionParameter newExecutionKeyParameter(PureMultiExecution multiExecution, Multiplicity multiplicity, MutableSet<String> javaParameterNames)
    {
        return newExecutionParameter(new Variable(multiExecution.executionKey, "String", multiplicity), javaParameterNames);
    }

    private ExecutionParameter newExecutionParameter(Variable legendParameter, MutableSet<String> javaParameterNames)
    {
        String javaParameterName = JavaSourceHelper.toValidJavaIdentifier(legendParameter.name);
        if (!javaParameterNames.add(javaParameterName))
        {
            String initialJavaParameterName = javaParameterName;
            int i = 2;
            javaParameterName = initialJavaParameterName + "$" + i;
            while (!javaParameterNames.add(javaParameterName))
            {
                i++;
                javaParameterName = initialJavaParameterName + "$" + i;
            }
        }
        return newExecutionParameter(legendParameter, javaParameterName);
    }

    private ExecutionParameter newExecutionParameter(Variable variable, String javaParamName)
    {
        String javaParamRawType = getVariableJavaClassName(variable, true);
        String serviceParamRawType = getVariableJavaClassName(variable, false);
        return new ExecutionParameter(variable, javaParamName, javaParamRawType, serviceParamRawType);
    }

    private String getStreamProviderParameterName(ListIterable<ExecutionParameter> parameters)
    {
        MutableSet<String> parameterNames = parameters.collect(ExecutionParameter::getJavaParamName, Sets.mutable.ofInitialCapacity(parameters.size()));
        String name = PREFERRED_STREAM_PROVIDER_PARAMETER_NAMES.detect(n -> !parameterNames.contains(n));
        if (name == null)
        {
            String prefix = "";
            while (name == null)
            {
                prefix += "_";
                name = PREFERRED_STREAM_PROVIDER_PARAMETER_NAMES.asLazy().collect(prefix::concat).detect(n -> !parameterNames.contains(n));
            }
        }
        return name;
    }

    private String getVariableJavaClassName(Variable variable, boolean usePrimitive)
    {
        Class<?> cls = getVariableJavaClass(variable, usePrimitive);
        if (cls != null)
        {
            return cls.getSimpleName();
        }

        StringBuilder builder = appendPackagePrefixIfPresent(new StringBuilder());
        EntityPaths.forEachPathElement(((PackageableType)variable.genericType.rawType).fullPath, name -> ((builder.length() == 0) ? builder : builder.append('.')).append(JavaSourceHelper.toValidJavaIdentifier(name)));
        return builder.toString();
    }

    private static Class<?> getVariableJavaClass(Variable variable, boolean usePrimitive)
    {
        switch (((PackageableType)variable.genericType.rawType).fullPath)
        {
            case "String":
            {
                return String.class;
            }
            case "Integer":
            {
                return usePrimitive && isToOne(variable.multiplicity) ? long.class : Long.class;
            }
            case "Float":
            {
                return usePrimitive && isToOne(variable.multiplicity) ? double.class : Double.class;
            }
            case "Decimal":
            {
                return BigDecimal.class;
            }
            case "Boolean":
            {
                return usePrimitive && isToOne(variable.multiplicity) ? boolean.class : Boolean.class;
            }
            case "StrictDate":
            {
                return LocalDate.class;
            }
            case "DateTime":
            {
                return ZonedDateTime.class;
            }
            case "Date":
            {
                return Temporal.class;
            }
            case "Byte":
            {
                return usePrimitive && isToOne(variable.multiplicity) ?
                        byte.class :
                        (variable.multiplicity.isUpperBoundGreaterThan(1) ? InputStream.class : Byte.class);
            }
            default:
            {
                return null;
            }
        }
    }

    private static boolean isToOne(Multiplicity multiplicity)
    {
        return (multiplicity.lowerBound == 1) && multiplicity.isUpperBoundEqualTo(1);
    }

    static ServiceExecutionClassGenerator newGenerator(String packagePrefix)
    {
        return new ServiceExecutionClassGenerator(packagePrefix);
    }

    public static class KeyedPlan
    {
        private final String key;
        private final String resourceSuffix;

        private KeyedPlan(String key, String resourceSuffix)
        {
            this.key = key;
            this.resourceSuffix = resourceSuffix;
        }

        public String getKey()
        {
            return this.key;
        }

        public String getResourceSuffix()
        {
            return this.resourceSuffix;
        }
    }

    public static class ExecutionParameter
    {
        private final Variable variable;
        private final String javaParamName;
        private final String javaParamRawType;
        private final String serviceParamRawType;

        private ExecutionParameter(Variable variable, String javaParamName, String javaParamRawType, String serviceParamRawType)
        {
            this.variable = variable;
            this.javaParamName = javaParamName;
            this.javaParamRawType = javaParamRawType;
            this.serviceParamRawType = serviceParamRawType;
        }

        @SuppressWarnings("unused")
        public String getLegendParamName()
        {
            return this.variable.name;
        }

        @SuppressWarnings("unused")
        public String getJavaParamName()
        {
            return this.javaParamName;
        }

        @SuppressWarnings("unused")
        public String getServiceParameterType()
        {
            return this.serviceParamRawType;
        }

        @SuppressWarnings("unused")
        public Multiplicity getMultiplicity()
        {
            return this.variable.multiplicity;
        }

        @SuppressWarnings("unused")
        public String getJavaSignature()
        {
            return appendParameter(new StringBuilder()).toString();
        }

        StringBuilder appendParameter(StringBuilder builder)
        {
            return appendTypeString(builder).append(' ').append(this.javaParamName);
        }

        StringBuilder appendTypeString(StringBuilder builder)
        {
            return ("Byte".equals(((PackageableType)variable.genericType.rawType).fullPath) || !getMultiplicity().isUpperBoundGreaterThan(1)) ?
                    builder.append(this.javaParamRawType) :
                    builder.append("List<? extends ").append(this.javaParamRawType).append('>');
        }
    }
}
