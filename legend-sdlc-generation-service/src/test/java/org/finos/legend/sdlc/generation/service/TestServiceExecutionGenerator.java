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

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import io.github.classgraph.ClassGraph;
import org.eclipse.collections.api.factory.Lists;
import org.eclipse.collections.api.factory.Maps;
import org.eclipse.collections.api.factory.Sets;
import org.eclipse.collections.api.set.MutableSet;
import org.eclipse.collections.impl.utility.Iterate;
import org.eclipse.collections.impl.utility.LazyIterate;
import org.finos.legend.engine.language.pure.compiler.toPureGraph.PureModel;
import org.finos.legend.engine.language.pure.dsl.service.execution.AbstractServicePlanExecutor;
import org.finos.legend.engine.language.pure.dsl.service.execution.OperationalContext;
import org.finos.legend.engine.language.pure.dsl.service.execution.ServiceRunner;
import org.finos.legend.engine.language.pure.dsl.service.execution.ServiceRunnerInput;
import org.finos.legend.engine.language.pure.dsl.service.execution.ServiceVariable;
import org.finos.legend.engine.language.pure.dsl.service.generation.ServicePlanGenerator;
import org.finos.legend.engine.language.pure.grammar.from.PureGrammarParser;
import org.finos.legend.engine.plan.execution.PlanExecutor;
import org.finos.legend.engine.plan.execution.cache.ExecutionCache;
import org.finos.legend.engine.plan.execution.cache.ExecutionCacheStats;
import org.finos.legend.engine.plan.execution.cache.graphFetch.GraphFetchCacheKey;
import org.finos.legend.engine.plan.execution.cache.graphFetch.GraphFetchCrossAssociationKeys;
import org.finos.legend.engine.plan.execution.graphFetch.GraphFetchExecutionConfiguration;
import org.finos.legend.engine.plan.execution.nodes.helpers.platform.JavaHelper;
import org.finos.legend.engine.plan.execution.result.Result;
import org.finos.legend.engine.plan.execution.result.StreamingResult;
import org.finos.legend.engine.plan.execution.result.json.JsonStreamingResult;
import org.finos.legend.engine.plan.execution.result.serialization.SerializationFormat;
import org.finos.legend.engine.plan.execution.stores.StoreExecutorConfiguration;
import org.finos.legend.engine.plan.execution.stores.StoreType;
import org.finos.legend.engine.plan.generation.extension.PlanGeneratorExtension;
import org.finos.legend.engine.plan.platform.PlanPlatform;
import org.finos.legend.engine.plan.platform.java.JavaSourceHelper;
import org.finos.legend.engine.protocol.functionJar.metamodel.FunctionJar;
import org.finos.legend.engine.protocol.pure.m3.PackageableElement;
import org.finos.legend.engine.protocol.pure.m3.function.LambdaFunction;
import org.finos.legend.engine.protocol.pure.m3.multiplicity.Multiplicity;
import org.finos.legend.engine.protocol.pure.m3.valuespecification.Variable;
import org.finos.legend.engine.protocol.pure.m3.valuespecification.constant.PackageableType;
import org.finos.legend.engine.protocol.pure.v1.model.context.PureModelContextData;
import org.finos.legend.engine.protocol.pure.v1.model.executionPlan.CompositeExecutionPlan;
import org.finos.legend.engine.protocol.pure.v1.model.executionPlan.ExecutionPlan;
import org.finos.legend.engine.protocol.pure.v1.model.executionPlan.SingleExecutionPlan;
import org.finos.legend.engine.protocol.pure.v1.model.packageableElement.service.Execution;
import org.finos.legend.engine.protocol.pure.v1.model.packageableElement.service.KeyedExecutionParameter;
import org.finos.legend.engine.protocol.pure.v1.model.packageableElement.service.PureExecution;
import org.finos.legend.engine.protocol.pure.v1.model.packageableElement.service.PureMultiExecution;
import org.finos.legend.engine.protocol.pure.v1.model.packageableElement.service.PureSingleExecution;
import org.finos.legend.engine.protocol.pure.v1.model.packageableElement.service.Service;
import org.finos.legend.engine.pure.code.core.LegendPureCoreExtension;
import org.finos.legend.engine.shared.core.identity.Identity;
import org.finos.legend.engine.shared.core.url.StreamProvider;
import org.finos.legend.pure.m3.navigation.PrimitiveUtilities;
import org.finos.legend.pure.runtime.java.compiled.compiler.MemoryFileManager;
import org.finos.legend.pure.runtime.java.compiled.generation.orchestrator.VoidLog;
import org.finos.legend.sdlc.language.pure.compiler.toPureGraph.PureModelBuilder;
import org.finos.legend.sdlc.serialization.EntityLoader;
import org.finos.legend.sdlc.tools.entity.EntityPaths;
import org.junit.AfterClass;
import org.junit.Assert;
import org.junit.Before;
import org.junit.BeforeClass;
import org.junit.Rule;
import org.junit.Test;
import org.junit.rules.TemporaryFolder;

import javax.tools.Diagnostic;
import javax.tools.DiagnosticCollector;
import javax.tools.JavaCompiler;
import javax.tools.JavaFileObject;
import javax.tools.SimpleJavaFileObject;
import javax.tools.ToolProvider;
import java.io.BufferedReader;
import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.io.OutputStream;
import java.lang.reflect.Constructor;
import java.lang.reflect.Field;
import java.lang.reflect.InvocationTargetException;
import java.lang.reflect.Method;
import java.lang.reflect.Modifier;
import java.lang.reflect.Type;
import java.math.BigDecimal;
import java.net.URL;
import java.net.URLClassLoader;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.time.ZonedDateTime;
import java.time.temporal.Temporal;
import java.util.Arrays;
import java.util.Collection;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.ServiceLoader;
import java.util.Set;
import java.util.Spliterator;
import java.util.Spliterators;
import java.util.TreeSet;
import java.util.concurrent.Callable;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.CyclicBarrier;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.function.Supplier;
import java.util.stream.Collectors;
import java.util.stream.Stream;
import java.util.stream.StreamSupport;

public class TestServiceExecutionGenerator
{
    private static String CLASSPATH;
    private static PureModelContextData PURE_MODEL_CONTEXT_DATA;
    private static PureModel PURE_MODEL;
    private static Map<String, Service> SERVICES;
    private static Map<String, FunctionJar> FUNCTIONJARS;
    private static ObjectMapper OBJECT_MAPPER;

    @Rule
    public TemporaryFolder tmpFolder = new TemporaryFolder();
    public Path generatedSourcesDirectory;
    public Path classesDirectory;

    @BeforeClass
    public static void setUp() throws Exception
    {
        CLASSPATH = new ClassGraph().getClasspath();
        String resourceName = "org/finos/legend/sdlc/generation/service";
        URL url = Thread.currentThread().getContextClassLoader().getResource(resourceName);
        if (url == null)
        {
            throw new RuntimeException("Could not find resource: " + resourceName);
        }
        try (EntityLoader entityLoader = EntityLoader.newEntityLoader(Paths.get(url.toURI())))
        {
            PureModelBuilder.PureModelWithContextData pureModelWithContextData = PureModelBuilder.newBuilder().withEntities(entityLoader.getAllEntities()).build();
            PURE_MODEL_CONTEXT_DATA = pureModelWithContextData.getPureModelContextData();
            PURE_MODEL = pureModelWithContextData.getPureModel();
        }
        SERVICES = Iterate.groupByUniqueKey(PURE_MODEL_CONTEXT_DATA.getElementsOfType(Service.class), PackageableElement::getPath);
        FUNCTIONJARS = Iterate.groupByUniqueKey(PURE_MODEL_CONTEXT_DATA.getElementsOfType(FunctionJar.class), PackageableElement::getPath);
        OBJECT_MAPPER = new ObjectMapper();
    }

    @AfterClass
    public static void tearDown()
    {
        CLASSPATH = null;
        PURE_MODEL_CONTEXT_DATA = null;
        PURE_MODEL = null;
        SERVICES = null;
        OBJECT_MAPPER = null;
    }

    @Before
    public void setUpDirectories() throws Exception
    {
        this.generatedSourcesDirectory = this.tmpFolder.newFolder("generated-sources", "java").toPath();
        this.classesDirectory = this.tmpFolder.newFolder("classes").toPath();
    }

    @Test
    public void testSimpleService() throws Exception
    {
        String packagePrefix = "org.finos";
        Service service = getService("service::ModelToModelService");
        generateAndCompile(packagePrefix, service);
    }

    @Test
    public void testSimpleServiceWithParam() throws Exception
    {
        String packagePrefix = "org.finos";
        Service service = getService("service::ModelToModelServiceWithParam");
        ClassLoader classLoader = generateAndCompile(packagePrefix, service);
        assertExecuteMethods(classLoader, "org.finos.service.ModelToModelServiceWithParam", String.class);
    }

    @Test
    public void testSimpleServiceWithPureOneByteParam() throws Exception
    {
        String packagePrefix = "org.finos";
        Service service = getService("service::ModelToModelServiceWithPureOneByteParam");
        ClassLoader classLoader = generateAndCompile(packagePrefix, service);
        assertExecuteMethods(classLoader, "org.finos.service.ModelToModelServiceWithPureOneByteParam", byte.class);
    }

    @Test
    public void testSimpleServiceWithZeroOneByteParam() throws Exception
    {
        String packagePrefix = "org.finos";
        Service service = getService("service::ModelToModelServiceWithZeroOneByteParam");
        ClassLoader classLoader = generateAndCompile(packagePrefix, service);
        assertExecuteMethods(classLoader, "org.finos.service.ModelToModelServiceWithZeroOneByteParam", Byte.class);
    }

    @Test
    public void testSimpleServiceWithZeroManyByteParam() throws Exception
    {
        String packagePrefix = "org.finos";
        Service service = getService("service::ModelToModelServiceWithZeroManyByteParam");
        ClassLoader classLoader = generateAndCompile(packagePrefix, service);
        assertExecuteMethods(classLoader, "org.finos.service.ModelToModelServiceWithZeroManyByteParam", InputStream.class);
    }

    @Test
    public void testSimpleMultiService() throws Exception
    {
        String packagePrefix = "org.finos";
        Service service = getService("service::ModelToModelServiceMulti");
        ClassLoader classLoader = generateAndCompile(packagePrefix, service);
        assertExecuteMethods(classLoader, "org.finos.service.ModelToModelServiceMulti", String.class);
    }

    @Test
    public void testSimpleRelational() throws Exception
    {
        String packagePrefix = "org.finos";
        Service service = getService("service::RelationalService");
        ClassLoader classLoader = generateAndCompile(packagePrefix, service);
        assertExecuteMethods(classLoader, "org.finos.service.RelationalService");
    }

    @Test
    public void testSimpleRelationalForFunctionJar() throws Exception
    {
        String packagePrefix = "org.finos";
        FunctionJar functionJar = getFunctionJar("functionJar::RelationalFunctionJar");
        ClassLoader classLoader = generateAndCompileFunctionJar(packagePrefix, Collections.singletonList(functionJar));
        assertExecuteMethods(classLoader, "org.finos.functionJar.RelationalFunctionJar");
    }

    @Test
    public void testServiceAndFunctionJarWithExecutorService() throws Exception
    {
        String packagePrefix = "org.finos";
        FunctionJar functionJar = getFunctionJar("functionJar::RelationalFunctionJar");
        ClassLoader classLoader = generateAndCompileFunctionJarWithExecutorService(packagePrefix, Collections.singletonList(functionJar));
        assertExecuteMethods(classLoader, "org.finos.functionJar.RelationalFunctionJar");
    }

    @Test
    public void testRelationalWithParams() throws Exception
    {
        String packagePrefix = "org.finos";
        Service service = getService("service::RelationalServiceWithParams");
        ClassLoader classLoader = generateAndCompile(packagePrefix, service);
        assertExecuteMethods(classLoader, "org.finos.service.RelationalServiceWithParams", String.class, String.class);
    }

    @Test
    public void testRelationalWithEnumParams() throws Exception
    {
        String packagePrefix = "org.finos";
        Service enumParamService = getService("service::RelationalServiceWithEnumParams");
        Service reusedEnumParamService = getService("service::RelationalServiceWithEnumParamsReused");
        ClassLoader classLoader = generateAndCompile(packagePrefix, Lists.fixedSize.of(enumParamService, reusedEnumParamService));
        assertExecuteMethods(classLoader, "org.finos.service.RelationalServiceWithEnumParams", classLoader.loadClass("org.finos.model.Country"), classLoader.loadClass("org.finos.model._enum.Country"), String.class);
        assertExecuteMethods(classLoader, "org.finos.service.RelationalServiceWithEnumParamsReused", classLoader.loadClass("org.finos.model.Country"), classLoader.loadClass("org.finos.model._enum.Country"), String.class);
    }

    @Test
    public void testRelationalWithNoExecutionParams() throws Exception
    {
        String packagePrefix = "org.finos";
        Service enumParamService = getService("service::RelationalServiceWithNoExecutionParams");
        ClassLoader classLoader = generateAndCompile(packagePrefix, Lists.fixedSize.of(enumParamService));
        assertExecuteMethods(classLoader, "org.finos.service.RelationalServiceWithNoExecutionParams", String.class);
    }

    @Test
    public void testEnumParamServiceExecutionUsingServiceRunnerAPI() throws Exception
    {
        Service service = getService("service::RelationalServiceWithEnumParams");
        ClassLoader classLoader = generateAndCompile("org.finos", service);

        Class<?> countryClass = classLoader.loadClass("org.finos.model.Country");
        Object[] countryValues = countryClass.getEnumConstants();
        Class<?> countryNameClass = classLoader.loadClass("org.finos.model._enum.Country");
        Object[] countryNameValues = countryNameClass.getEnumConstants();

        try (JavaHelper.ThreadContextClassLoaderScope ignored = JavaHelper.withCurrentThreadContextClassLoader(classLoader))
        {
            ServiceRunner multiParamServiceRunner = findServiceRunnerByPath("service::RelationalServiceWithEnumParams");
            assertServiceVariables(multiParamServiceRunner,
                    new ServiceVariable("cou", countryClass, new Multiplicity(0, 1)),
                    new ServiceVariable("couName", countryNameClass, new Multiplicity(1, 1)),
                    new ServiceVariable("name", String.class, new Multiplicity(1, 1))
            );
            IllegalArgumentException e1 = Assert.assertThrows(IllegalArgumentException.class, () -> multiParamServiceRunner.run(ServiceRunnerInput.newInstance()));
            Assert.assertEquals("Unexpected number of parameters. Expected parameter size: 3, Passed parameter size: 0", e1.getMessage());

            IllegalArgumentException e2 = Assert.assertThrows(IllegalArgumentException.class, () -> multiParamServiceRunner.run(ServiceRunnerInput.newInstance().withArgs(Arrays.asList(countryValues[0], countryValues[1]))));
            Assert.assertEquals("Unexpected number of parameters. Expected parameter size: 3, Passed parameter size: 2", e2.getMessage());

            List<Object> args1 = Arrays.asList(countryValues[0], "1", "John");
            IllegalArgumentException e3 = Assert.assertThrows(IllegalArgumentException.class, () -> multiParamServiceRunner.run(ServiceRunnerInput.newInstance().withArgs(args1)));
            Assert.assertEquals("Invalid provided parameter(s): [Invalid enum value 1 for model::enum::Country, valid enum values: [America, Europe, India]]", e3.getMessage());

            JsonNode expected = OBJECT_MAPPER.readTree("{\"columns\":[{\"name\":\"Last Name\",\"type\":\"String\"},{\"name\":\"Country\",\"type\":\"String\"}],\"rows\":[{\"values\":[\"Johnson\",\"America\"]},{\"values\":[\"Peterson\",\"America\"]}]}");
            Assert.assertEquals(expected, OBJECT_MAPPER.readTree(multiParamServiceRunner.run(ServiceRunnerInput.newInstance().withArgs(Arrays.asList(countryValues[0], countryNameValues[0], "John")).withSerializationFormat(SerializationFormat.PURE))));

        }
    }

    @Test
    public void testResultSimpleService() throws Exception
    {
        String packagePrefix = "org.finos";
        String servicePath = "service::ModelToModelService";
        Service service = getService(servicePath);
        ClassLoader classLoader = generateAndCompile(packagePrefix, service);
        assertExecuteMethods(classLoader, "org.finos.service.ModelToModelService");

        Class<?> executionClass = classLoader.loadClass("org.finos.service.ModelToModelService");
        Method method = executionClass.getMethod("execute", StreamProvider.class);
        Assert.assertTrue(AbstractServicePlanExecutor.class.isAssignableFrom(executionClass));
        AbstractServicePlanExecutor executor = (AbstractServicePlanExecutor) executionClass.getConstructor().newInstance();
        Assert.assertEquals(servicePath, executor.getServicePath());
        try (JavaHelper.ThreadContextClassLoaderScope scope = JavaHelper.withCurrentThreadContextClassLoader(classLoader))
        {
            assertJsonResult(
                    "{\"builder\":{\"_type\":\"json\"},\"values\":{\"defects\":[],\"source\":{\"defects\":[],\"source\":{\"number\":1,\"record\":\"{\\\"firstName\\\":\\\"firstName 73\\\",\\\"lastName\\\":\\\"lastName 79\\\",\\\"age\\\":27}\"}," +
                            "\"value\":{\"age\":27,\"firstName\":\"firstName 73\",\"lastName\":\"lastName 79\"}},\"value\":{\"age\":27,\"fullName\":\"firstName 73 lastName 79\"}}}",
                    (Result) method.invoke(executor, AbstractServicePlanExecutor.newStreamProvider("[{\"firstName\":\"John\", \"lastName\":\"Smith\", \"age\":\"10\" }]")));
            assertJsonResult(
                    "{\"builder\":{\"_type\":\"json\"},\"values\":{\"defects\":[],\"source\":{\"defects\":[],\"source\":{\"number\":1,\"record\":\"{\\\"firstName\\\":\\\"firstName 73\\\",\\\"lastName\\\":\\\"lastName 79\\\",\\\"age\\\":27}\"}," +
                            "\"value\":{\"age\":27,\"firstName\":\"firstName 73\",\"lastName\":\"lastName 79\"}},\"value\":{\"age\":27,\"fullName\":\"firstName 73 lastName 79\"}}}",
                    (Result) method.invoke(executor, AbstractServicePlanExecutor.newStreamProvider("[{\"firstName\":\"John\", \"lastName\":\"Smith\", \"age\":\"10\" }, {\"firstName\":\"John2\", \"lastName\":\"Smith2\", \"age\":\"10\" }]")));
            assertJsonResult(
                    "{\"builder\":{\"_type\":\"json\"},\"values\":{\"defects\":[],\"source\":{\"defects\":[],\"source\":{\"number\":1,\"record\":\"{\\\"firstName\\\":\\\"firstName 73\\\",\\\"lastName\\\":\\\"lastName 79\\\",\\\"age\\\":27}\"}," +
                            "\"value\":{\"age\":27,\"firstName\":\"firstName 73\",\"lastName\":\"lastName 79\"}},\"value\":{\"age\":27,\"fullName\":\"firstName 73 lastName 79\"}}}",
                    (Result) method.invoke(executor, AbstractServicePlanExecutor.newStreamProvider("[{\"firstName\":\"John\", \"lastName\":\"Smith\", \"age\":\"10\" }, {\"firstName\":\"John2\", \"lastName\":\"Smith2\", \"age\":\"10\" },  {\"firstName\":\"John3\", \"lastName\":\"Smith3\", \"age\":\"10\" }]")));

        }
    }

    @Test
    public void testAllServices() throws Exception
    {
        String packagePrefix = "io.biz";
        Collection<Service> services = getAllServices();
        ClassLoader classLoader = generateAndCompile(packagePrefix, services);
        assertExecuteMethods(classLoader, "io.biz.service.ModelToModelService");
        assertExecuteMethods(classLoader, "io.biz.service.ModelToModelServiceWithParam", String.class);
        assertExecuteMethods(classLoader, "io.biz.service.ModelToModelServiceMulti", String.class);
    }

    @Test
    public void testServiceExecutionUsingServiceRunnerAPI() throws Exception
    {
        ClassLoader classLoader = generateAndCompile("org.finos", getAllServices());

        try (JavaHelper.ThreadContextClassLoaderScope ignored = JavaHelper.withCurrentThreadContextClassLoader(classLoader))
        {
            // No Param Model To Model Service
            ServiceRunner noParamServiceRunner = findServiceRunnerByPath("service::ModelToModelService");
            assertServiceVariables(noParamServiceRunner);
            IllegalArgumentException e = Assert.assertThrows(IllegalArgumentException.class, () -> noParamServiceRunner.run(ServiceRunnerInput.newInstance().withArgs(Collections.singletonList("a"))));
            Assert.assertEquals("Unexpected number of parameters. Expected parameter size: 0, Passed parameter size: 1", e.getMessage());

            String expectedOutput = "{\"builder\":{\"_type\":\"json\"},\"values\":{\"defects\":[],\"source\":{\"defects\":[],\"source\":{\"number\":1,\"record\":\"{\\\"firstName\\\":\\\"firstName 73\\\",\\\"lastName\\\":\\\"lastName 79\\\",\\\"age\\\":27}\"}," +
                    "\"value\":{\"age\":27,\"firstName\":\"firstName 73\",\"lastName\":\"lastName 79\"}},\"value\":{\"age\":27,\"fullName\":\"firstName 73 lastName 79\"}}}";
            Assert.assertEquals(OBJECT_MAPPER.readTree(expectedOutput), OBJECT_MAPPER.readTree(noParamServiceRunner.run(ServiceRunnerInput.newInstance())));


            // Multi Param Model To Model Service
            ServiceRunner multiParamServiceRunner = findServiceRunnerByPath("service::ModelToModelServiceWithMultipleParams");
            assertServiceVariables(multiParamServiceRunner,
                    new ServiceVariable("i_s", String.class, new Multiplicity(1, 1)),
                    new ServiceVariable("i_i", Long.class, new Multiplicity(1, 1)),
                    new ServiceVariable("i_f", Double.class, new Multiplicity(1, 1)),
                    new ServiceVariable("i_dec", BigDecimal.class, new Multiplicity(1, 1)),
                    new ServiceVariable("i_b", Boolean.class, new Multiplicity(1, 1)),
                    new ServiceVariable("i_sd", LocalDate.class, new Multiplicity(1, 1)),
                    new ServiceVariable("i_dt", ZonedDateTime.class, new Multiplicity(1, 1)),
                    new ServiceVariable("i_d", Temporal.class, new Multiplicity(1, 1)),
                    new ServiceVariable("i_oi", Long.class, new Multiplicity(0, 1)),
                    new ServiceVariable("i_li", Long.class, new Multiplicity(0, null))
            );
            IllegalArgumentException e1 = Assert.assertThrows(IllegalArgumentException.class, () -> multiParamServiceRunner.run(ServiceRunnerInput.newInstance()));
            Assert.assertEquals("Unexpected number of parameters. Expected parameter size: 10, Passed parameter size: 0", e1.getMessage());

            IllegalArgumentException e2 = Assert.assertThrows(IllegalArgumentException.class, () -> multiParamServiceRunner.run(ServiceRunnerInput.newInstance().withArgs(Arrays.asList("1", 2, 3.0))));
            Assert.assertEquals("Unexpected number of parameters. Expected parameter size: 10, Passed parameter size: 3", e2.getMessage());

            List<Object> args1 = Arrays.asList(1, 2, 3.0, new BigDecimal("4.0"), true, LocalDate.now(), ZonedDateTime.of(LocalDateTime.now(), ZoneId.of("UTC")), LocalDateTime.now(), 5, Arrays.asList(6, 7));
            IllegalArgumentException e3 = Assert.assertThrows(IllegalArgumentException.class, () -> multiParamServiceRunner.run(ServiceRunnerInput.newInstance().withArgs(args1)));
            Assert.assertEquals("Invalid provided parameter(s): [Unable to process 'String' parameter, value: 1.]", e3.getMessage());

            List<Object> args2 = Arrays.asList("1", null, 3.0, new BigDecimal("4.0"), true, LocalDate.now(), ZonedDateTime.of(LocalDateTime.now(), ZoneId.of("UTC")), LocalDateTime.now(), 5, Arrays.asList(6, 7));
            IllegalArgumentException e4 = Assert.assertThrows(IllegalArgumentException.class, () -> multiParamServiceRunner.run(ServiceRunnerInput.newInstance().withArgs(args2)));
            Assert.assertEquals("Missing external parameter(s): i_i:Integer[1]", e4.getMessage());

            List<Object> arg3 = Arrays.asList("1", 2, 3.0, new BigDecimal("4.0"), true, LocalDate.now(), ZonedDateTime.of(LocalDateTime.now(), ZoneId.of("UTC")), LocalDateTime.now(), 5, Arrays.asList(1, "hello"));
            IllegalArgumentException e5 = Assert.assertThrows(IllegalArgumentException.class, () -> multiParamServiceRunner.run(ServiceRunnerInput.newInstance().withArgs(arg3).withSerializationFormat(SerializationFormat.PURE)));
            Assert.assertEquals("Invalid provided parameter(s): [Unable to process 'Integer' parameter, value: 'hello' is not parsable.]", e5.getMessage());

            JsonNode expected = OBJECT_MAPPER.readTree("[{\"age\":22,\"fullName\":\"Peter Smith\"},{\"age\":23,\"fullName\":\"John Johnson\"}]");
            Assert.assertEquals(expected, OBJECT_MAPPER.readTree(multiParamServiceRunner.run(ServiceRunnerInput.newInstance().withArgs(Arrays.asList("1", 2, 3.0, new BigDecimal("4.0"), true, LocalDate.now(), ZonedDateTime.of(LocalDateTime.now(), ZoneId.of("UTC")), LocalDateTime.now(), 5, Arrays.asList(6, 7))).withSerializationFormat(SerializationFormat.PURE))));
            Assert.assertEquals(expected, OBJECT_MAPPER.readTree(multiParamServiceRunner.run(ServiceRunnerInput.newInstance().withArgs(Arrays.asList("1", 2L, 3.0D, new BigDecimal("4.0"), true, LocalDate.now(), ZonedDateTime.of(LocalDateTime.now(), ZoneId.of("UTC")), LocalDateTime.now(), null, Arrays.asList(6, 7))).withSerializationFormat(SerializationFormat.PURE))));
            Assert.assertEquals(expected, OBJECT_MAPPER.readTree(multiParamServiceRunner.run(ServiceRunnerInput.newInstance().withArgs(Arrays.asList("1", 2L, 3.0f, new BigDecimal("4.0"), true, LocalDate.now(), ZonedDateTime.of(LocalDateTime.now(), ZoneId.of("UTC")), LocalDateTime.now(), null, Arrays.asList(6, 7))).withSerializationFormat(SerializationFormat.PURE))));
            int x = 2;
            float y = 2.0f;
            Assert.assertEquals(expected, OBJECT_MAPPER.readTree(multiParamServiceRunner.run(ServiceRunnerInput.newInstance().withArgs(Arrays.asList("1", x, y, new BigDecimal("4.0"), true, LocalDate.now(), ZonedDateTime.of(LocalDateTime.now(), ZoneId.of("UTC")), LocalDateTime.now(), null, Arrays.asList(6, 7))).withSerializationFormat(SerializationFormat.PURE))));
            Assert.assertEquals(expected, OBJECT_MAPPER.readTree(multiParamServiceRunner.run(ServiceRunnerInput.newInstance().withArgs(Arrays.asList("1", x, x, new BigDecimal("4.0"), true, LocalDate.now(), ZonedDateTime.of(LocalDateTime.now(), ZoneId.of("UTC")), LocalDateTime.now(), null, 7)).withSerializationFormat(SerializationFormat.PURE))));
            Assert.assertEquals(expected, OBJECT_MAPPER.readTree(multiParamServiceRunner.run(ServiceRunnerInput.newInstance().withArgs(Arrays.asList("1", x, x, new BigDecimal("4.0"), true, LocalDate.now(), ZonedDateTime.of(LocalDateTime.now(), ZoneId.of("UTC")), LocalDateTime.now(), null, null)).withSerializationFormat(SerializationFormat.PURE))));
        }
    }

    @Test
    public void testDefaultKeyServiceHasTheSingleExecutionShapePlusExecuteWithKey() throws Exception
    {
        ClassLoader classLoader = generateAndCompile("org.finos", Lists.fixedSize.of(getService("service::ModelToModelServiceWithParam"), getService("service::ModelToModelServiceWithParamDefaultKey")));
        Class<?> singleClass = classLoader.loadClass("org.finos.service.ModelToModelServiceWithParam");
        Class<?> twinClass = classLoader.loadClass("org.finos.service.ModelToModelServiceWithParamDefaultKey");
        assertDefaultKeyTwinMethods(singleClass, twinClass);

        try (JavaHelper.ThreadContextClassLoaderScope ignored = JavaHelper.withCurrentThreadContextClassLoader(classLoader))
        {
            AbstractServicePlanExecutor single = (AbstractServicePlanExecutor) singleClass.getConstructor().newInstance();
            AbstractServicePlanExecutor twin = (AbstractServicePlanExecutor) twinClass.getConstructor().newInstance();
            ServiceRunner twinRunner = findServiceRunnerByPath("service::ModelToModelServiceWithParamDefaultKey");

            ServiceVariable var = new ServiceVariable("var", String.class, Multiplicity.PURE_ONE);
            assertServiceVariables(single, var);
            assertServiceVariables(twin, var);
            assertServiceVariables(twinRunner, var);
            Assert.assertEquals(getGraphFetchCrossAssociationKeyNames(single), getGraphFetchCrossAssociationKeyNames(twin));

            JsonNode primary = OBJECT_MAPPER.readTree(getModelToModelOutput("firstName 73 lastName 79"));
            JsonNode secondary = OBJECT_MAPPER.readTree(getModelToModelOutput("lastName 79, firstName 73"));
            StreamProvider streamProvider = AbstractServicePlanExecutor.newStreamProvider("{}");

            for (AbstractServicePlanExecutor executor : Arrays.asList(single, twin))
            {
                Class<?> cls = executor.getClass();
                Assert.assertEquals(primary, getResultJson((Result) cls.getMethod("execute", String.class).invoke(executor, "x")));
                Assert.assertEquals(primary, getResultJson((Result) cls.getMethod("execute", String.class, StreamProvider.class).invoke(executor, "x", streamProvider)));
                Assert.assertEquals(primary, getResultJson((Result) cls.getMethod("execute", String.class, StreamProvider.class).invoke(executor, "x", null)));
                Assert.assertEquals(primary, OBJECT_MAPPER.readTree(executor.run(ServiceRunnerInput.newInstance().withArgs(Collections.singletonList("x")))));
            }
            Assert.assertEquals(primary, OBJECT_MAPPER.readTree(twinRunner.run(ServiceRunnerInput.newInstance().withArgs(Collections.singletonList("x")))));
            IllegalArgumentException singleKeyFirst = Assert.assertThrows(IllegalArgumentException.class, () -> single.run(ServiceRunnerInput.newInstance().withArgs(Arrays.asList("secondary", "x"))));
            Assert.assertEquals("Unexpected number of parameters. Expected parameter size: 1, Passed parameter size: 2", singleKeyFirst.getMessage());
            Assert.assertEquals(secondary, OBJECT_MAPPER.readTree(twinRunner.run(ServiceRunnerInput.newInstance().withArgs(Arrays.asList("secondary", "x")))));

            Method executeWithKey = twinClass.getMethod("executeWithKey", String.class, String.class);
            Method executeWithKeyAndStreamProvider = twinClass.getMethod("executeWithKey", String.class, String.class, StreamProvider.class);
            for (String key : Arrays.asList(null, "", "primary"))
            {
                Assert.assertEquals(String.valueOf(key), primary, getResultJson((Result) executeWithKey.invoke(twin, key, "x")));
                Assert.assertEquals(String.valueOf(key), primary, getResultJson((Result) executeWithKeyAndStreamProvider.invoke(twin, key, "x", streamProvider)));
            }
            Assert.assertEquals(secondary, getResultJson((Result) executeWithKey.invoke(twin, "secondary", "x")));
            Assert.assertEquals(secondary, getResultJson((Result) executeWithKeyAndStreamProvider.invoke(twin, "secondary", "x", streamProvider)));
            Assert.assertEquals(secondary, getResultJson((Result) executeWithKeyAndStreamProvider.invoke(twin, "secondary", "x", null)));

            InvocationTargetException unknown = Assert.assertThrows(InvocationTargetException.class, () -> executeWithKey.invoke(twin, "unknown", "x"));
            Assert.assertEquals(IllegalArgumentException.class, unknown.getCause().getClass());
            Assert.assertEquals("No plan exists for key: unknown. Available keys are : primary, secondary.", unknown.getCause().getMessage());
        }
    }

    @Test
    public void testDefaultKeyServicePlanResourcesAreTheBatchCompositeSubPlansWrittenAsSinglePlans() throws Exception
    {
        Service single = getService("service::ModelToModelServiceWithParam");
        Service service = getService("service::ModelToModelServiceWithParamDefaultKey");
        generateAndCompile("org.finos", Lists.fixedSize.of(single, service));

        ServicePlanGenerator.ServicePlanBatchResult batch = ServicePlanGenerator.generateServiceExecutionPlanBatch(Lists.mutable.with(single, service), PURE_MODEL, "vX_X_X", PlanPlatform.JAVA, "org.finos",
                Lists.mutable.withAll(ServiceLoader.load(LegendPureCoreExtension.class)).flatCollect(e -> e.extraPureCoreExtensions(PURE_MODEL.getExecutionSupport())),
                Lists.mutable.withAll(ServiceLoader.load(PlanGeneratorExtension.class)).flatCollect(PlanGeneratorExtension::getExtraPlanTransformers),
                1);
        ExecutionPlan composite = batch.perServicePlans.get(1);
        Assert.assertTrue(composite instanceof CompositeExecutionPlan);
        JsonNode compositePlans = OBJECT_MAPPER.readTree(ServiceExecutionGenerator.getDefaultJsonMapper().writeValueAsBytes(composite)).get("executionPlans");
        Assert.assertEquals(Sets.mutable.with("primary", "secondary"), Sets.mutable.<String>withAll(compositePlans::fieldNames));

        Path planDirectory = this.classesDirectory.resolve(Paths.get("plans", "org", "finos", "service"));
        JsonNode main = OBJECT_MAPPER.readTree(planDirectory.resolve("ModelToModelServiceWithParamDefaultKey.json").toFile());
        JsonNode secondary = OBJECT_MAPPER.readTree(planDirectory.resolve("ModelToModelServiceWithParamDefaultKey.key1.json").toFile());
        Assert.assertEquals(compositePlans.get("primary"), main);
        Assert.assertEquals(compositePlans.get("secondary"), secondary);

        Path mergedSources = this.tmpFolder.newFolder("merged-sources").toPath();
        JavaSourceHelper.writeJavaSourceFiles(mergedSources, batch.mergedJavaPlan);
        Set<String> generatedPlanJavaSources = getJavaSources(this.generatedSourcesDirectory);
        Assert.assertTrue(generatedPlanJavaSources.remove(Paths.get("org", "finos", "service", "ModelToModelServiceWithParam.java").toString()));
        Assert.assertTrue(generatedPlanJavaSources.remove(Paths.get("org", "finos", "service", "ModelToModelServiceWithParamDefaultKey.java").toString()));
        Assert.assertEquals(getJavaSources(mergedSources), generatedPlanJavaSources);
        String planPackage = Paths.get("_pure", "plan_org_finos_service_ModelToModelServiceWithParamDefaultKey").toString();
        Assert.assertEquals(
                Sets.mutable.with(planPackage + "_0", planPackage + "_1"),
                Sets.mutable.withAll(generatedPlanJavaSources).collectIf(s -> s.startsWith(planPackage), s -> s.substring(0, s.indexOf(File.separator, planPackage.length()))));

        for (JsonNode plan : Arrays.asList(main, secondary))
        {
            Assert.assertEquals("simple", plan.get("_type").asText());
            Assert.assertTrue(PlanExecutor.readExecutionPlan(OBJECT_MAPPER.writeValueAsString(plan)) instanceof SingleExecutionPlan);
            Assert.assertEquals(Collections.emptySet(), collectFieldNames(plan, Sets.mutable.empty()).intersect(Sets.mutable.with("defaultKey", "executionKeyName", "executionKeys", "executionPlans")));
            List<String> executionClasses = plan.findValuesAsText("executionClassFullName");
            Assert.assertFalse(executionClasses.isEmpty());
            executionClasses.forEach(c -> Assert.assertTrue(c, generatedPlanJavaSources.contains(c.replace(".", File.separator) + ".java")));
        }
    }

    @Test
    public void testDefaultKeyServiceReadsAnotherKeysPlanOnlyWhenExecutedWithThatKey() throws Exception
    {
        Path classes = generateAndCompileInNewFolders("twin", Collections.singletonList(getService("service::ModelToModelServiceWithParamDefaultKey")));
        Path secondaryPlan = classes.resolve(Paths.get("plans", "org", "finos", "service", "ModelToModelServiceWithParamDefaultKey.key1.json"));
        Path hiddenPlan = this.tmpFolder.newFolder("hidden").toPath().resolve("plan.json");
        Files.move(secondaryPlan, hiddenPlan);

        ClassLoader classLoader = newClassLoader(classes);
        JsonNode primary = OBJECT_MAPPER.readTree(getModelToModelOutput("firstName 73 lastName 79"));
        JsonNode secondary = OBJECT_MAPPER.readTree(getModelToModelOutput("lastName 79, firstName 73"));
        try (JavaHelper.ThreadContextClassLoaderScope ignored = JavaHelper.withCurrentThreadContextClassLoader(classLoader))
        {
            Class<?> twinClass = classLoader.loadClass("org.finos.service.ModelToModelServiceWithParamDefaultKey");
            Object twin = twinClass.getConstructor().newInstance();
            Method executeWithKey = twinClass.getMethod("executeWithKey", String.class, String.class);
            Assert.assertEquals(primary, getResultJson((Result) twinClass.getMethod("execute", String.class).invoke(twin, "x")));
            Assert.assertEquals(primary, getResultJson((Result) executeWithKey.invoke(twin, "primary", "x")));
            InvocationTargetException missing = Assert.assertThrows(InvocationTargetException.class, () -> executeWithKey.invoke(twin, "secondary", "x"));
            Assert.assertEquals("Could not find execution plan: plans/org/finos/service/ModelToModelServiceWithParamDefaultKey.key1.json", missing.getCause().getMessage());

            Files.move(hiddenPlan, secondaryPlan);
            Assert.assertEquals(secondary, getResultJson((Result) executeWithKey.invoke(twin, "secondary", "x")));
            Files.move(secondaryPlan, hiddenPlan);
            Assert.assertEquals(secondary, getResultJson((Result) executeWithKey.invoke(twin, "secondary", "x")));
            Files.move(hiddenPlan, secondaryPlan);

            Object configured = twinClass.getConstructor(StoreExecutorConfiguration[].class).newInstance((Object) new StoreExecutorConfiguration[0]);
            Assert.assertEquals(primary, getResultJson((Result) twinClass.getMethod("execute", String.class).invoke(configured, "x")));
            Assert.assertEquals(secondary, getResultJson((Result) executeWithKey.invoke(configured, "secondary", "x")));
        }
    }

    @Test
    public void testCallerOfTheSingleExecutionServiceCompilesLinksAndRunsAgainstTheDefaultKeyService() throws Exception
    {
        Service single = getService("service::ModelToModelServiceWithParam");
        Service twin = getService("service::ModelToModelServiceWithParamDefaultKey");
        Path singleClasses = generateAndCompileInNewFolders("single", Collections.singletonList(single));
        Path twinClasses = generateAndCompileInNewFolders("twin", Collections.singletonList(newService(single._package, single.name, twin.pattern, twin.execution)));

        String caller = "package org.finos.caller;\n" +
                "\n" +
                "import org.finos.legend.engine.language.pure.dsl.service.execution.AbstractServicePlanExecutor;\n" +
                "import org.finos.legend.engine.language.pure.dsl.service.execution.ServiceRunnerInput;\n" +
                "import org.finos.service.ModelToModelServiceWithParam;\n" +
                "\n" +
                "import java.util.Arrays;\n" +
                "import java.util.Collections;\n" +
                "import java.util.List;\n" +
                "\n" +
                "public class Caller\n" +
                "{\n" +
                "    public static List<Object> call()\n" +
                "    {\n" +
                "        ModelToModelServiceWithParam service = new ModelToModelServiceWithParam();\n" +
                "        return Arrays.<Object>asList(\n" +
                "                service.execute(\"x\"),\n" +
                "                service.execute(\"x\", AbstractServicePlanExecutor.newStreamProvider(\"{}\")),\n" +
                "                service.execute(\"x\", null),\n" +
                "                service.execute(eq(\"x\")),\n" +
                "                service.execute(eq(\"x\"), any()),\n" +
                "                service.run(ServiceRunnerInput.newInstance().withArgs(Collections.<Object>singletonList(\"x\"))));\n" +
                "    }\n" +
                "\n" +
                "    public static void stubbed(ModelToModelServiceWithParam service)\n" +
                "    {\n" +
                "        service.execute(any());\n" +
                "        service.execute(Caller.<String>any(), any());\n" +
                "    }\n" +
                "\n" +
                "    private static <T> T eq(T value)\n" +
                "    {\n" +
                "        return value;\n" +
                "    }\n" +
                "\n" +
                "    private static <T> T any()\n" +
                "    {\n" +
                "        return null;\n" +
                "    }\n" +
                "}\n";
        JsonNode primary = OBJECT_MAPPER.readTree(getModelToModelOutput("firstName 73 lastName 79"));
        Assert.assertEquals(Collections.nCopies(6, primary), assertCallerBindsAndRunsTheSameAgainstTheTwin("Caller", caller, singleClasses, twinClasses, SerializationFormat.DEFAULT));
    }

    @Test
    public void testDefaultKeyTwinsBindEveryParameterShapeLikeTheSingleExecutionService() throws Exception
    {
        Service integerParams = newSingleExecutionService(getService("service::ModelToModelServiceWithParam"), "ModelToModelServiceWithIntegerParams",
                new Variable("a", "Integer", Multiplicity.ZERO_ONE), new Variable("b", "Integer", Multiplicity.PURE_ONE), new Variable("c", "Integer", Multiplicity.ZERO_ONE));
        List<Service> singles = Lists.mutable.with(
                getService("service::ModelToModelService"),
                integerParams,
                getService("service::ModelToModelServiceWithZeroOneByteParam"),
                getService("service::ModelToModelServiceWithPureOneByteParam"),
                getService("service::ModelToModelServiceWithZeroManyByteParam"),
                getService("service::ModelToModelServiceWithNMultiplicityParam"),
                getService("service::ModelToModelServiceWithMultipleParams"),
                getService("service::RelationalServiceWithEnumParams"));
        Path singleClasses = generateAndCompileInNewFolders("single", singles);
        Path twinClasses = generateAndCompileInNewFolders("twin", Lists.mutable.withAll(singles).collect(s -> newDefaultKeyTwin(s, s.name)));

        ClassLoader singleClassLoader = newClassLoader(singleClasses);
        ClassLoader twinClassLoader = newClassLoader(twinClasses);
        for (Service single : singles)
        {
            String className = "org.finos." + single.getPath().replace(EntityPaths.PACKAGE_SEPARATOR, ".");
            Class<?> singleClass = singleClassLoader.loadClass(className);
            Class<?> twinClass = twinClassLoader.loadClass(className);
            assertDefaultKeyTwinMethods(singleClass, twinClass);
            Assert.assertEquals(className, describeServiceVariables(singleClass, singleClassLoader), describeServiceVariables(twinClass, twinClassLoader));
        }

        String calls = "        Long y = 5L;\n" +
                "        long z = 7L;\n" +
                "        Byte b = null;\n" +
                "        return Arrays.<Object>asList(\n" +
                "                new ModelToModelService().EXECUTE(null),\n" +
                "                new ModelToModelService().EXECUTE(),\n" +
                "                new ModelToModelServiceWithIntegerParams().EXECUTE(null, y, z, null),\n" +
                "                new ModelToModelServiceWithIntegerParams().EXECUTE(y, z, y),\n" +
                "                new ModelToModelServiceWithIntegerParams().EXECUTE(z, y, z),\n" +
                "                new ModelToModelServiceWithZeroOneByteParam().EXECUTE(b, null),\n" +
                "                new ModelToModelServiceWithZeroManyByteParam().EXECUTE(new ByteArrayInputStream(new byte[]{1, 2}), null),\n" +
                "                new ModelToModelServiceWithNMultiplicityParam().EXECUTE(Arrays.asList(\"a\", \"b\"), null),\n" +
                "                new ModelToModelServiceWithMultipleParams().EXECUTE(\"1\", 2L, 3.0, new BigDecimal(\"4.0\"), true, LocalDate.of(2020, 1, 1), ZonedDateTime.of(2020, 1, 1, 0, 0, 0, 0, ZoneId.of(\"UTC\")), LocalDateTime.of(2020, 1, 1, 0, 0), null, Arrays.asList(6L, 7L), null),\n" +
                "                new RelationalServiceWithEnumParams().EXECUTE(Country.AMEA, org.finos.model._enum.Country.America, \"John\", null));\n" +
                "    }\n" +
                "\n" +
                "    public static Object compiledButNotRunAsTheEngineOnlyTakesByteStreams()\n" +
                "    {\n" +
                "        return new ModelToModelServiceWithPureOneByteParam().EXECUTE((byte) 1, null);\n";
        String caller = "package org.finos.caller;\n" +
                "\n" +
                "import org.finos.model.Country;\n" +
                "import org.finos.service.ModelToModelService;\n" +
                "import org.finos.service.ModelToModelServiceWithIntegerParams;\n" +
                "import org.finos.service.ModelToModelServiceWithMultipleParams;\n" +
                "import org.finos.service.ModelToModelServiceWithNMultiplicityParam;\n" +
                "import org.finos.service.ModelToModelServiceWithPureOneByteParam;\n" +
                "import org.finos.service.ModelToModelServiceWithZeroManyByteParam;\n" +
                "import org.finos.service.ModelToModelServiceWithZeroOneByteParam;\n" +
                "import org.finos.service.RelationalServiceWithEnumParams;\n" +
                "\n" +
                "import java.io.ByteArrayInputStream;\n" +
                "import java.math.BigDecimal;\n" +
                "import java.time.LocalDate;\n" +
                "import java.time.LocalDateTime;\n" +
                "import java.time.ZoneId;\n" +
                "import java.time.ZonedDateTime;\n" +
                "import java.util.Arrays;\n" +
                "import java.util.List;\n" +
                "\n" +
                "public class CLASS\n" +
                "{\n" +
                "    public static List<Object> call()\n" +
                "    {\n" +
                calls +
                "    }\n" +
                "}\n";
        List<JsonNode> results = assertCallerBindsAndRunsTheSameAgainstTheTwin("ShapeCaller", caller.replace("CLASS", "ShapeCaller").replace("EXECUTE(", "execute("), singleClasses, twinClasses, SerializationFormat.PURE);
        Assert.assertEquals(OBJECT_MAPPER.readTree("{\"columns\":[{\"name\":\"Last Name\",\"type\":\"String\"},{\"name\":\"Country\",\"type\":\"String\"}],\"rows\":[{\"values\":[\"Johnson\",\"America\"]},{\"values\":[\"Peterson\",\"America\"]}]}"), results.get(results.size() - 1));

        Path keyedCaller = this.tmpFolder.newFolder().toPath();
        for (String key : Arrays.asList("other", "default", ""))
        {
            String className = "KeyedShapeCaller" + key.length();
            Assert.assertEquals(Collections.emptyList(), compileCaller(className, caller.replace("CLASS", className).replace("EXECUTE(", "executeWithKey(\"" + key + "\", ").replace(", )", ")"), twinClasses, keyedCaller));
            Assert.assertEquals(key, results, runCaller(className, keyedCaller, twinClasses, SerializationFormat.PURE));
        }
    }

    @Test
    public void testMultiServiceGainingADefaultKeyDropsTheKeyVariableSoNameBasedCallersSilentlyRunTheDefaultAsAccepted() throws Exception
    {
        Service withDefault = getService("service::ModelToModelServiceWithParamDefaultKey");
        PureMultiExecution defaultExecution = (PureMultiExecution) withDefault.execution;
        PureMultiExecution noDefaultExecution = new PureMultiExecution();
        noDefaultExecution.func = defaultExecution.func;
        noDefaultExecution.executionKey = defaultExecution.executionKey;
        noDefaultExecution.executionParameters = defaultExecution.executionParameters;
        Service withoutDefault = newService(withDefault._package, "ModelToModelServiceWithParamNoDefaultKey", withDefault.pattern, noDefaultExecution);

        ClassLoader classLoader = generateAndCompile("org.finos", Lists.fixedSize.of(withoutDefault, withDefault));
        Class<?> before = classLoader.loadClass("org.finos.service.ModelToModelServiceWithParamNoDefaultKey");
        Class<?> after = classLoader.loadClass("org.finos.service.ModelToModelServiceWithParamDefaultKey");
        TestServiceExecutionClassGenerator.assertExecuteMethodsExist(before, String.class, String.class);
        Assert.assertThrows(NoSuchMethodException.class, () -> before.getMethod("executeWithKey", String.class, String.class));
        Assert.assertThrows(NoSuchMethodException.class, () -> after.getMethod("execute", String.class, String.class));
        Assert.assertThrows(NoSuchMethodException.class, () -> after.getMethod("execute", String.class, String.class, StreamProvider.class));
        TestServiceExecutionClassGenerator.assertExecuteMethodsExist(after, String.class);
        TestServiceExecutionClassGenerator.assertMethodsExist(after, "executeWithKey", String.class, String.class);

        try (JavaHelper.ThreadContextClassLoaderScope ignored = JavaHelper.withCurrentThreadContextClassLoader(classLoader))
        {
            ServiceRunner beforeRunner = findServiceRunnerByPath("service::ModelToModelServiceWithParamNoDefaultKey");
            ServiceRunner afterRunner = findServiceRunnerByPath("service::ModelToModelServiceWithParamDefaultKey");
            assertServiceVariables(beforeRunner, new ServiceVariable("executionKey", String.class, Multiplicity.PURE_ONE), new ServiceVariable("var", String.class, Multiplicity.PURE_ONE));
            assertServiceVariables(afterRunner, new ServiceVariable("var", String.class, Multiplicity.PURE_ONE));

            JsonNode primary = OBJECT_MAPPER.readTree(getModelToModelOutput("firstName 73 lastName 79"));
            JsonNode secondary = OBJECT_MAPPER.readTree(getModelToModelOutput("lastName 79, firstName 73"));
            Assert.assertEquals(secondary, OBJECT_MAPPER.readTree(beforeRunner.run(ServiceRunnerInput.newInstance().withArgs(Arrays.asList("secondary", "x")))));
            Assert.assertEquals(primary, OBJECT_MAPPER.readTree(beforeRunner.run(ServiceRunnerInput.newInstance().withArgs(Arrays.asList("primary", "x")))));
            Assert.assertEquals(primary, OBJECT_MAPPER.readTree(afterRunner.run(ServiceRunnerInput.newInstance().withArgs(Collections.singletonList("x")))));
            Assert.assertEquals(secondary, OBJECT_MAPPER.readTree(afterRunner.run(ServiceRunnerInput.newInstance().withArgs(Arrays.asList("secondary", "x")))));
            Assert.assertEquals(secondary, getResultJson((Result) after.getMethod("executeWithKey", String.class, String.class).invoke(afterRunner, "secondary", "x")));
            Assert.assertEquals(secondary, OBJECT_MAPPER.readTree((String) after.getMethod("runWithKey", String.class, ServiceRunnerInput.class).invoke(afterRunner, "secondary", ServiceRunnerInput.newInstance().withArgs(Collections.singletonList("x")))));

            Map<String, Object> argumentsByName = Maps.mutable.with("executionKey", "secondary", "var", "x");
            Assert.assertEquals(secondary, OBJECT_MAPPER.readTree(beforeRunner.run(ServiceRunnerInput.newInstance().withArgs(getArgumentsByVariableName(beforeRunner, argumentsByName)))));
            Assert.assertEquals(primary, OBJECT_MAPPER.readTree(afterRunner.run(ServiceRunnerInput.newInstance().withArgs(getArgumentsByVariableName(afterRunner, argumentsByName)))));
        }
    }

    @Test
    public void testPositionalArgumentsWithTheKeyFirstRunThatExecutionAsForAMultiWithoutADefault() throws Exception
    {
        ClassLoader classLoader = generateAndCompile("org.finos", Lists.fixedSize.of(getService("service::ModelToModelServiceWithParamDefaultKey")));
        Class<?> twinClass = classLoader.loadClass("org.finos.service.ModelToModelServiceWithParamDefaultKey");
        try (JavaHelper.ThreadContextClassLoaderScope ignored = JavaHelper.withCurrentThreadContextClassLoader(classLoader))
        {
            AbstractServicePlanExecutor runner = (AbstractServicePlanExecutor) twinClass.getConstructor().newInstance();
            JsonNode primary = OBJECT_MAPPER.readTree(getModelToModelOutput("firstName 73 lastName 79"));
            JsonNode secondary = OBJECT_MAPPER.readTree(getModelToModelOutput("lastName 79, firstName 73"));
            Assert.assertEquals(primary, runPositionally(runner, "x"));
            Assert.assertEquals(secondary, runPositionally(runner, "secondary", "x"));
            Assert.assertEquals(primary, runPositionally(runner, "primary", "x"));
            Assert.assertEquals(primary, runPositionally(runner, "", "x"));
            Assert.assertEquals(primary, runPositionally(runner, null, "x"));

            ServiceRunnerInput keyed = ServiceRunnerInput.newInstance().withArgs(Arrays.asList("secondary", "x"));
            ByteArrayOutputStream stream = new ByteArrayOutputStream();
            runner.run(keyed, stream);
            Assert.assertEquals(secondary, OBJECT_MAPPER.readTree(stream.toString()));
            stream = new ByteArrayOutputStream();
            runner.run(keyed, null, stream);
            Assert.assertEquals(secondary, OBJECT_MAPPER.readTree(stream.toString()));
            Assert.assertEquals(secondary, getResultJson(runner.execute(keyed, null)));

            IllegalArgumentException unknownKey = Assert.assertThrows(IllegalArgumentException.class, () -> runPositionally(runner, "bronze", "x"));
            Assert.assertEquals("No plan exists for key: bronze. Available keys are : primary, secondary.", unknownKey.getMessage());
            for (List<Object> args : Arrays.<List<Object>>asList(Arrays.asList(1L, "x"), Arrays.asList("secondary", "x", "y"), Collections.emptyList()))
            {
                IllegalArgumentException wrongCount = Assert.assertThrows(args.toString(), IllegalArgumentException.class, () -> runner.run(ServiceRunnerInput.newInstance().withArgs(args)));
                Assert.assertTrue(wrongCount.getMessage(), wrongCount.getMessage().startsWith("Unexpected number of parameters"));
            }
            InvocationTargetException keyTwice = Assert.assertThrows(InvocationTargetException.class, () -> twinClass.getMethod("runWithKey", String.class, ServiceRunnerInput.class).invoke(runner, "secondary", keyed));
            Assert.assertTrue(keyTwice.getCause().getMessage(), keyTwice.getCause().getMessage().startsWith("Unexpected number of parameters"));
            for (String defaultKey : Arrays.asList("primary", "", null))
            {
                InvocationTargetException defaultKeyTwice = Assert.assertThrows(String.valueOf(defaultKey), InvocationTargetException.class, () -> twinClass.getMethod("runWithKey", String.class, ServiceRunnerInput.class).invoke(runner, defaultKey, keyed));
                Assert.assertTrue(defaultKeyTwice.getCause().getMessage(), defaultKeyTwice.getCause().getMessage().startsWith("Unexpected number of parameters"));
            }
        }
    }

    private static JsonNode runPositionally(ServiceRunner runner, Object... args) throws IOException
    {
        return OBJECT_MAPPER.readTree(runner.run(ServiceRunnerInput.newInstance().withArgs(Arrays.asList(args))));
    }

    @Test
    public void testMultiServiceGainingADefaultKeyRebindsARecompiledKeyedCallWithANullLastArgumentToTheDefaultAsAccepted() throws Exception
    {
        PureMultiExecution model = (PureMultiExecution) getService("service::ModelToModelServiceWithParamDefaultKey").execution;
        PureMultiExecution withDefault = new PureMultiExecution();
        withDefault.func = new LambdaFunction();
        withDefault.func.body = model.func.body;
        withDefault.func.parameters = Collections.singletonList(new Variable("var", "String", Multiplicity.ZERO_ONE));
        withDefault.executionKey = model.executionKey;
        withDefault.executionParameters = model.executionParameters;
        withDefault.defaultKey = model.defaultKey;
        PureMultiExecution withoutDefault = new PureMultiExecution();
        withoutDefault.func = withDefault.func;
        withoutDefault.executionKey = withDefault.executionKey;
        withoutDefault.executionParameters = withDefault.executionParameters;
        Path beforeClasses = generateAndCompileInNewFolders("before", Collections.singletonList(newService("service", "OptionalParamService", "/optional", withoutDefault)));
        Path afterClasses = generateAndCompileInNewFolders("after", Collections.singletonList(newService("service", "OptionalParamService", "/optional", withDefault)));

        String caller = "package org.finos.caller;\n" +
                "\n" +
                "import org.finos.service.OptionalParamService;\n" +
                "\n" +
                "import java.util.Collections;\n" +
                "import java.util.List;\n" +
                "\n" +
                "public class NullLastArgumentCaller\n" +
                "{\n" +
                "    public static List<Object> call()\n" +
                "    {\n" +
                "        return Collections.<Object>singletonList(new OptionalParamService().execute(\"secondary\", null));\n" +
                "    }\n" +
                "}\n";
        Path callerBefore = this.tmpFolder.newFolder().toPath();
        Path callerAfter = this.tmpFolder.newFolder().toPath();
        Assert.assertEquals(Collections.emptyList(), compileCaller("NullLastArgumentCaller", caller, beforeClasses, callerBefore));
        Assert.assertEquals(Collections.emptyList(), compileCaller("NullLastArgumentCaller", caller, afterClasses, callerAfter));
        JsonNode primary = OBJECT_MAPPER.readTree(getModelToModelOutput("firstName 73 lastName 79"));
        JsonNode secondary = OBJECT_MAPPER.readTree(getModelToModelOutput("lastName 79, firstName 73"));
        Assert.assertEquals(Collections.singletonList(secondary), runCaller("NullLastArgumentCaller", callerBefore, beforeClasses, SerializationFormat.DEFAULT));
        Assert.assertEquals(Collections.singletonList(primary), runCaller("NullLastArgumentCaller", callerAfter, afterClasses, SerializationFormat.DEFAULT));
    }

    @Test
    public void testKeyedPlanResourceNamesAreSafeAndCaseDistinctForArbitraryKeys() throws Exception
    {
        PureMultiExecution model = (PureMultiExecution) getService("service::ModelToModelServiceWithParamDefaultKey").execution;
        List<String> keys = Arrays.asList("primary", "Primary", "PRIMARY", "a:b", "../a", "a/b", "with space", "q\"uote\\");
        PureMultiExecution execution = new PureMultiExecution();
        execution.func = model.func;
        execution.executionKey = model.executionKey;
        execution.defaultKey = "primary";
        execution.executionParameters = Lists.mutable.empty();
        for (int i = 0; i < keys.size(); i++)
        {
            execution.executionParameters.add(newKeyedExecutionParameter(keys.get(i), model.executionParameters.get(i % 2)));
        }
        Service service = newService("service", "UnsafeKeysService", "/unsafeKeys", execution);
        ClassLoader classLoader = generateAndCompile("org.finos", service);

        List<String> planResources;
        try (Stream<Path> paths = Files.list(this.classesDirectory.resolve(Paths.get("plans", "org", "finos", "service"))))
        {
            planResources = paths.map(p -> p.getFileName().toString()).sorted().collect(Collectors.toList());
        }
        Assert.assertEquals(Arrays.asList("UnsafeKeysService.json", "UnsafeKeysService.key1.json", "UnsafeKeysService.key2.json", "UnsafeKeysService.key3.json", "UnsafeKeysService.key4.json", "UnsafeKeysService.key5.json", "UnsafeKeysService.key6.json", "UnsafeKeysService.key7.json"), planResources);

        JsonNode primary = OBJECT_MAPPER.readTree(getModelToModelOutput("firstName 73 lastName 79"));
        JsonNode secondary = OBJECT_MAPPER.readTree(getModelToModelOutput("lastName 79, firstName 73"));
        try (JavaHelper.ThreadContextClassLoaderScope ignored = JavaHelper.withCurrentThreadContextClassLoader(classLoader))
        {
            Class<?> serviceClass = classLoader.loadClass("org.finos.service.UnsafeKeysService");
            Object executor = serviceClass.getConstructor().newInstance();
            Method executeWithKey = serviceClass.getMethod("executeWithKey", String.class, String.class);
            for (int i = 0; i < keys.size(); i++)
            {
                Assert.assertEquals(keys.get(i), ((i % 2) == 0) ? primary : secondary, getResultJson((Result) executeWithKey.invoke(executor, keys.get(i), "x")));
            }
            InvocationTargetException unknown = Assert.assertThrows(InvocationTargetException.class, () -> executeWithKey.invoke(executor, "secondary", "x"));
            Assert.assertEquals("No plan exists for key: secondary. Available keys are : ../a, PRIMARY, Primary, a/b, a:b, primary, q\"uote\\, with space.", unknown.getCause().getMessage());
        }
    }

    @Test
    public void testKeyedExecutionsRunOnTheConfiguredPlanExecutor() throws Exception
    {
        ClassLoader classLoader = generateAndCompile("org.finos", getService("service::ModelToModelServiceWithParamDefaultKey"));
        JsonNode secondary = OBJECT_MAPPER.readTree(getModelToModelOutput("lastName 79, firstName 73"));
        AtomicInteger storeTypeReads = new AtomicInteger();
        StoreExecutorConfiguration countingConfiguration = () ->
        {
            storeTypeReads.incrementAndGet();
            return StoreType.InMemory;
        };
        StoreExecutorConfiguration[] configurations = {countingConfiguration};
        try (JavaHelper.ThreadContextClassLoaderScope ignored = JavaHelper.withCurrentThreadContextClassLoader(classLoader))
        {
            Class<?> twinClass = classLoader.loadClass("org.finos.service.ModelToModelServiceWithParamDefaultKey");
            AbstractServicePlanExecutor twin = (AbstractServicePlanExecutor) twinClass.getConstructor(StoreExecutorConfiguration[].class).newInstance((Object) configurations);
            int storeTypeReadsAtConstruction = storeTypeReads.get();
            Assert.assertNotEquals(0, storeTypeReadsAtConstruction);
            configurations[0] = () ->
            {
                throw new IllegalStateException("store executor configurations read after construction");
            };

            Method executeWithKey = twinClass.getMethod("executeWithKey", String.class, String.class);
            Assert.assertEquals(secondary, getResultJson((Result) executeWithKey.invoke(twin, "secondary", "x")));
            Assert.assertEquals(storeTypeReadsAtConstruction, storeTypeReads.get());
            Map<String, ?> keyedExecutors = getKeyedExecutors(twin);
            Assert.assertEquals(Collections.singleton("secondary"), keyedExecutors.keySet());
            Assert.assertSame(getPlanExecutor(twin), getPlanExecutor(keyedExecutors.get("secondary")));

            twin.setGraphFetchBatchMemoryLimit(1);
            for (String key : Arrays.asList("secondary", "primary"))
            {
                Throwable t = Assert.assertThrows(Throwable.class, () -> getResultJson((Result) executeWithKey.invoke(twin, key, "x")));
                while ((t.getCause() != null) && !String.valueOf(t.getMessage()).startsWith("Maximum memory reached"))
                {
                    t = t.getCause();
                }
                Assert.assertEquals(key, "Maximum memory reached when processing the graphFetch. Try reducing batch size of graphFetch fetch operation.", t.getMessage());
            }
            twin.setGraphFetchBatchMemoryLimit(new GraphFetchExecutionConfiguration().getGraphFetchBatchMemoryHardLimit());
            Assert.assertEquals(secondary, getResultJson((Result) executeWithKey.invoke(twin, "secondary", "x")));
        }
    }

    @Test
    public void testConcurrentFirstUseOfExecuteWithKeyCreatesOneKeyedExecutorPerKey() throws Exception
    {
        Service twin = newDefaultKeyTwin(getService("service::ModelToModelServiceWithParam"), "ManyKeysService", "default", "a", "b", "c");
        Path classes = generateAndCompileInNewFolders("many-keys", Collections.singletonList(twin));
        Map<String, AtomicInteger> resourceReads = new ConcurrentHashMap<>();
        ClassLoader classLoader = new URLClassLoader(new URL[]{classes.toUri().toURL()}, Thread.currentThread().getContextClassLoader())
        {
            @Override
            public URL getResource(String name)
            {
                resourceReads.computeIfAbsent(name, n -> new AtomicInteger()).incrementAndGet();
                return super.getResource(name);
            }
        };
        JsonNode expected = OBJECT_MAPPER.readTree(getModelToModelOutput("firstName 73 lastName 79"));
        List<String> keys = Arrays.asList("a", "b", "c");
        int threadsPerKey = 8;
        Class<?> twinClass = classLoader.loadClass("org.finos.service.ManyKeysService");
        Object service = twinClass.getConstructor().newInstance();
        Method executeWithKey = twinClass.getMethod("executeWithKey", String.class, String.class);
        CyclicBarrier barrier = new CyclicBarrier(keys.size() * threadsPerKey);
        ExecutorService pool = Executors.newFixedThreadPool(keys.size() * threadsPerKey);
        try
        {
            List<Future<JsonNode>> results = Lists.mutable.empty();
            for (String key : keys)
            {
                for (int i = 0; i < threadsPerKey; i++)
                {
                    results.add(pool.submit(() ->
                    {
                        try (JavaHelper.ThreadContextClassLoaderScope ignored = JavaHelper.withCurrentThreadContextClassLoader(classLoader))
                        {
                            barrier.await();
                            return getResultJson((Result) executeWithKey.invoke(service, key, "x"));
                        }
                    }));
                }
            }
            for (Future<JsonNode> result : results)
            {
                Assert.assertEquals(expected, result.get());
            }
        }
        finally
        {
            pool.shutdownNow();
        }
        Assert.assertEquals(Sets.mutable.withAll(keys), Sets.mutable.withAll(getKeyedExecutors(service).keySet()));
        for (int i = 1; i <= keys.size(); i++)
        {
            Assert.assertEquals(1, resourceReads.get("plans/org/finos/service/ManyKeysService.key" + i + ".json").get());
        }
    }

    @Test
    public void testCrossStoreGraphFetchServiceAndItsDefaultKeyTwinHaveTheSameCrossAssociationKeys() throws Exception
    {
        ClassLoader classLoader = generateAndCompileCrossStoreServicesAndTwins();
        String expected = "[{\"fullName\":\"P1\",\"firm\":{\"name\":\"F1\"}},{\"fullName\":\"P2\",\"firm\":{\"name\":\"F2\"}},{\"fullName\":\"P3\",\"firm\":null},{\"fullName\":\"P4\",\"firm\":{\"name\":\"F1\"}}]";
        try (JavaHelper.ThreadContextClassLoaderScope ignored = JavaHelper.withCurrentThreadContextClassLoader(classLoader))
        {
            ServiceRunner single = (ServiceRunner) classLoader.loadClass("org.finos.test.XStoreService").getConstructor().newInstance();
            Class<?> twinClass = classLoader.loadClass("org.finos.test.XStoreServiceDefaultKey");
            ServiceRunner twin = (ServiceRunner) twinClass.getConstructor().newInstance();
            Assert.assertEquals(Collections.singletonList("<default, root.firm@test_Firm>"), getGraphFetchCrossAssociationKeyNames(single));
            Assert.assertEquals(getGraphFetchCrossAssociationKeyNames(single), getGraphFetchCrossAssociationKeyNames(twin));

            ServiceRunnerInput input = ServiceRunnerInput.newInstance().withSerializationFormat(SerializationFormat.PURE);
            Assert.assertEquals(expected, single.run(input));
            Assert.assertEquals(expected, twin.run(input));
            Assert.assertEquals(expected, twinClass.getMethod("runWithKey", String.class, ServiceRunnerInput.class).invoke(twin, "other", input));
        }
    }

    @Test
    public void testOtherKeysDoNotShareTheGraphFetchCachesGivenForTheDefault() throws Exception
    {
        ClassLoader classLoader = generateAndCompileCrossStoreServicesAndTwins();
        try (JavaHelper.ThreadContextClassLoaderScope ignored = JavaHelper.withCurrentThreadContextClassLoader(classLoader))
        {
            Class<?> twinClass = classLoader.loadClass("org.finos.test.XStoreServiceDefaultKey");
            AbstractServicePlanExecutor twin = (AbstractServicePlanExecutor) twinClass.getConstructor().newInstance();
            Method runWithKey = twinClass.getMethod("runWithKey", String.class, ServiceRunnerInput.class);
            Method executeWithKey = twinClass.getMethod("executeWithKey", String.class, ServiceRunnerInput.class, StreamProvider.class);
            RecordingCache cache = new RecordingCache();
            Map<GraphFetchCrossAssociationKeys, ExecutionCache<GraphFetchCacheKey, List<Object>>> caches = Collections.singletonMap(twin.getGraphFetchCrossAssociationKeys().get(0), cache);
            Supplier<ServiceRunnerInput> input = () -> ServiceRunnerInput.newInstance()
                    .withOperationalContext(OperationalContext.newInstance().withGraphFetchCrossAssociationKeysCacheConfig(caches))
                    .withSerializationFormat(SerializationFormat.PURE);

            String expected = twin.run(input.get());
            Assert.assertTrue(cache.calls.get() > 0);

            cache.calls.set(0);
            Assert.assertEquals(expected, runWithKey.invoke(twin, "other", input.get()));
            Assert.assertEquals(expected, twin.run(input.get().withArgs(Collections.singletonList("other"))));
            Assert.assertEquals(expected, serialize((Result) executeWithKey.invoke(twin, "other", input.get(), null), SerializationFormat.PURE));
            Assert.assertEquals(0, cache.calls.get());

            Assert.assertEquals(expected, runWithKey.invoke(twin, "default", input.get()));
            Assert.assertEquals(expected, twin.run(input.get().withArgs(Collections.singletonList("default"))));
            Assert.assertTrue(cache.calls.get() > 0);
        }
    }

    private static class RecordingCache implements ExecutionCache<GraphFetchCacheKey, List<Object>>
    {
        private final Map<GraphFetchCacheKey, List<Object>> entries = new ConcurrentHashMap<>();
        private final AtomicInteger calls = new AtomicInteger();

        @Override
        public List<Object> get(GraphFetchCacheKey key, Callable<? extends List<Object>> valueLoader)
        {
            this.calls.incrementAndGet();
            return this.entries.computeIfAbsent(key, k ->
            {
                try
                {
                    return valueLoader.call();
                }
                catch (Exception e)
                {
                    throw new RuntimeException(e);
                }
            });
        }

        @Override
        public List<Object> getIfPresent(GraphFetchCacheKey key)
        {
            this.calls.incrementAndGet();
            return this.entries.get(key);
        }

        @Override
        public Map<? extends GraphFetchCacheKey, ? extends List<Object>> getAllPresent(Iterable<? extends GraphFetchCacheKey> keys)
        {
            this.calls.incrementAndGet();
            Map<GraphFetchCacheKey, List<Object>> present = new HashMap<>();
            keys.forEach(key ->
            {
                List<Object> value = this.entries.get(key);
                if (value != null)
                {
                    present.put(key, value);
                }
            });
            return present;
        }

        @Override
        public void put(GraphFetchCacheKey key, List<Object> value)
        {
            this.calls.incrementAndGet();
            this.entries.put(key, value);
        }

        @Override
        public void putAll(Map<? extends GraphFetchCacheKey, ? extends List<Object>> keyValues)
        {
            this.calls.incrementAndGet();
            this.entries.putAll(keyValues);
        }

        @Override
        public void invalidate(GraphFetchCacheKey key)
        {
            this.calls.incrementAndGet();
            this.entries.remove(key);
        }

        @Override
        public void invalidateAll(Iterable<? extends GraphFetchCacheKey> keys)
        {
            this.calls.incrementAndGet();
            keys.forEach(this.entries::remove);
        }

        @Override
        public void invalidateAll()
        {
            this.calls.incrementAndGet();
            this.entries.clear();
        }

        @Override
        public long estimatedSize()
        {
            return this.entries.size();
        }

        @Override
        public ExecutionCacheStats stats()
        {
            throw new UnsupportedOperationException();
        }
    }

    @Test
    public void testKeyedServiceRunnerInputEntryPointsPassIdentityAndSerializationFormat() throws Exception
    {
        ClassLoader classLoader = generateAndCompileCrossStoreServicesAndTwins();
        try (JavaHelper.ThreadContextClassLoaderScope ignored = JavaHelper.withCurrentThreadContextClassLoader(classLoader))
        {
            AbstractServicePlanExecutor single = (AbstractServicePlanExecutor) classLoader.loadClass("org.finos.test.CurrentUserService").getConstructor().newInstance();
            Class<?> twinClass = classLoader.loadClass("org.finos.test.CurrentUserServiceDefaultKey");
            AbstractServicePlanExecutor twin = (AbstractServicePlanExecutor) twinClass.getConstructor().newInstance();
            Method runWithKey = twinClass.getMethod("runWithKey", String.class, ServiceRunnerInput.class);
            Method runWithKeyToStream = twinClass.getMethod("runWithKey", String.class, ServiceRunnerInput.class, OutputStream.class);
            Method runWithKeyAndStreamProviderToStream = twinClass.getMethod("runWithKey", String.class, ServiceRunnerInput.class, StreamProvider.class, OutputStream.class);
            Method executeWithKey = twinClass.getMethod("executeWithKey", String.class, ServiceRunnerInput.class, StreamProvider.class);
            Set<String> outputs = Sets.mutable.empty();
            for (String user : Arrays.asList("P1", "P2"))
            {
                for (SerializationFormat format : Arrays.asList(SerializationFormat.PURE, SerializationFormat.DEFAULT))
                {
                    ServiceRunnerInput input = ServiceRunnerInput.newInstance().withIdentity(new Identity(user)).withSerializationFormat(format);
                    String expected = single.run(input);
                    Assert.assertTrue(expected, expected.contains("\"fullName\":\"" + user + "\"") && !expected.contains("\"fullName\":\"" + ("P1".equals(user) ? "P2" : "P1") + "\""));
                    Assert.assertEquals(serialize(single.execute(input, null), format), expected);
                    Assert.assertTrue(expected, outputs.add(expected));
                    for (String key : Arrays.asList(null, "", "default", "other"))
                    {
                        String description = user + " " + format + " " + key;
                        Assert.assertEquals(description, expected, runWithKey.invoke(twin, key, input));
                        ByteArrayOutputStream stream = new ByteArrayOutputStream();
                        runWithKeyToStream.invoke(twin, key, input, stream);
                        Assert.assertEquals(description, expected, stream.toString());
                        stream = new ByteArrayOutputStream();
                        runWithKeyAndStreamProviderToStream.invoke(twin, key, input, null, stream);
                        Assert.assertEquals(description, expected, stream.toString());
                        Assert.assertEquals(description, expected, serialize((Result) executeWithKey.invoke(twin, key, input, null), format));
                        ServiceRunnerInput positional = ServiceRunnerInput.newInstance().withArgs(Collections.singletonList(key)).withIdentity(new Identity(user)).withSerializationFormat(format);
                        Assert.assertEquals(description, expected, twin.run(positional));
                        Assert.assertEquals(description, expected, serialize(twin.execute(positional, null), format));
                    }
                }
            }
            Assert.assertEquals(Collections.singleton("other"), getKeyedExecutors(twin).keySet());
        }
    }

    @Test
    public void testKeyedOverloadsBindTypedArgumentsForEveryArityAndANullQueryArgumentIsAsAmbiguousAsInTheSingle() throws Exception
    {
        Service model = getService("service::ModelToModelServiceWithParam");
        List<Service> singles = Lists.mutable.with(
                getService("service::ModelToModelService"),
                model,
                newSingleExecutionService(model, "TwoParamService", new Variable("a", "String", Multiplicity.ZERO_ONE), new Variable("b", "Integer", Multiplicity.ZERO_ONE)));
        Path singleClasses = generateAndCompileInNewFolders("single", singles);
        Path twinClasses = generateAndCompileInNewFolders("twin", Lists.mutable.withAll(singles).collect(s -> newDefaultKeyTwin(s, s.name)));

        String caller = "package org.finos.caller;\n" +
                "\n" +
                "import org.finos.legend.engine.language.pure.dsl.service.execution.ServiceRunnerInput;\n" +
                "import org.finos.legend.engine.shared.core.url.StreamProvider;\n" +
                "import org.finos.service.ModelToModelService;\n" +
                "import org.finos.service.ModelToModelServiceWithParam;\n" +
                "import org.finos.service.TwoParamService;\n" +
                "\n" +
                "import java.io.ByteArrayOutputStream;\n" +
                "import java.util.Arrays;\n" +
                "import java.util.Collections;\n" +
                "import java.util.List;\n" +
                "\n" +
                "public class OverloadCaller\n" +
                "{\n" +
                "    public static List<Object> call()\n" +
                "    {\n" +
                "        ServiceRunnerInput none = ServiceRunnerInput.newInstance();\n" +
                "        ServiceRunnerInput one = ServiceRunnerInput.newInstance().withArgs(Collections.<Object>singletonList(\"x\"));\n" +
                "        ServiceRunnerInput two = ServiceRunnerInput.newInstance().withArgs(Arrays.<Object>asList(\"x\", 1L));\n" +
                "        StreamProvider streamProvider = null;\n" +
                "        String s = null;\n" +
                "        ByteArrayOutputStream stream = new ByteArrayOutputStream();\n" +
                "        new ModelToModelServiceWithParam().runWithKey(\"other\", one, null, stream);\n" +
                "        return Arrays.<Object>asList(\n" +
                "                new ModelToModelService().executeWithKey(\"other\"),\n" +
                "                new ModelToModelService().executeWithKey(\"other\", null),\n" +
                "                new ModelToModelService().executeWithKey(\"other\", none, null),\n" +
                "                new ModelToModelService().runWithKey(\"other\", none),\n" +
                "                new ModelToModelServiceWithParam().executeWithKey(\"other\", \"x\"),\n" +
                "                new ModelToModelServiceWithParam().executeWithKey(\"other\", \"x\", null),\n" +
                "                new ModelToModelServiceWithParam().executeWithKey(\"other\", one, null),\n" +
                "                new ModelToModelServiceWithParam().executeWithKey(\"other\", one, streamProvider),\n" +
                "                stream.toString(),\n" +
                "                new TwoParamService().executeWithKey(\"other\", \"x\", 1L),\n" +
                "                new TwoParamService().executeWithKey(\"other\", s, null, null),\n" +
                "                new TwoParamService().executeWithKey(\"other\", two, null));\n" +
                "    }\n" +
                "}\n";
        Path callerClasses = this.tmpFolder.newFolder().toPath();
        Assert.assertEquals(Collections.emptyList(), compileCaller("OverloadCaller", caller, twinClasses, callerClasses));
        JsonNode primary = OBJECT_MAPPER.readTree(getModelToModelOutput("firstName 73 lastName 79"));
        Assert.assertEquals(Collections.nCopies(12, primary), runCaller("OverloadCaller", callerClasses, twinClasses, SerializationFormat.DEFAULT));

        String nullCaller = "package org.finos.caller;\n" +
                "\n" +
                "import org.finos.service.ModelToModelServiceWithParam;\n" +
                "\n" +
                "public class NullCaller\n" +
                "{\n" +
                "    public static Object call(ModelToModelServiceWithParam service)\n" +
                "    {\n" +
                "        return CALL;\n" +
                "    }\n" +
                "}\n";
        String singleNullCall = nullCaller.replace("CALL", "service.execute(null, null)");
        String twinNullCall = nullCaller.replace("CALL", "service.executeWithKey(\"other\", null, null)");
        assertSingleAmbiguityError("execute", compileCaller("NullCaller", singleNullCall, singleClasses, this.tmpFolder.newFolder().toPath()));
        assertSingleAmbiguityError("execute", compileCaller("NullCaller", singleNullCall, twinClasses, this.tmpFolder.newFolder().toPath()));
        assertSingleAmbiguityError("executeWithKey", compileCaller("NullCaller", twinNullCall, twinClasses, this.tmpFolder.newFolder().toPath()));
    }

    private static void assertSingleAmbiguityError(String methodName, List<String> errors)
    {
        Assert.assertEquals(errors.toString(), 1, errors.size());
        Assert.assertTrue(errors.get(0), errors.get(0).contains("reference to " + methodName + " is ambiguous"));
    }

    private static List<Object> getArgumentsByVariableName(ServiceRunner runner, Map<String, ?> argumentsByName)
    {
        return runner.getServiceVariables().stream().map(v -> argumentsByName.get(v.getName())).collect(Collectors.toList());
    }

    private static String serialize(Result result, SerializationFormat format) throws IOException
    {
        ByteArrayOutputStream stream = new ByteArrayOutputStream();
        ((StreamingResult) result).stream(stream, format);
        return stream.toString();
    }

    private static PlanExecutor getPlanExecutor(Object serviceExecutor) throws ReflectiveOperationException
    {
        Field field = AbstractServicePlanExecutor.class.getDeclaredField("executor");
        field.setAccessible(true);
        return (PlanExecutor) field.get(serviceExecutor);
    }

    @SuppressWarnings("unchecked")
    private static Map<String, ?> getKeyedExecutors(Object serviceExecutor) throws ReflectiveOperationException
    {
        Field field = serviceExecutor.getClass().getDeclaredField("keyedExecutors");
        field.setAccessible(true);
        return (Map<String, ?>) field.get(serviceExecutor);
    }

    private ClassLoader generateAndCompileCrossStoreServicesAndTwins() throws Exception
    {
        URL url = Objects.requireNonNull(getClass().getClassLoader().getResource("generation/service/XStoreGraphFetchService.pure"));
        PureModelContextData modelData = PureGrammarParser.newInstance().parseModel(new String(Files.readAllBytes(Paths.get(url.toURI())), StandardCharsets.UTF_8));
        PureModelBuilder builder = PureModelBuilder.newBuilder();
        modelData.getElements().forEach(builder::addPackageableElement);
        List<Service> services = Lists.mutable.empty();
        modelData.getElementsOfType(Service.class).forEach(s -> services.addAll(Arrays.asList(s, newDefaultKeyTwin(s, s.name + "DefaultKey"))));
        return generateAndCompile("org.finos", services, builder.build().getPureModel(), this.generatedSourcesDirectory, this.classesDirectory);
    }

    private static void assertDefaultKeyTwinMethods(Class<?> singleClass, Class<?> twinClass) throws NoSuchMethodException
    {
        Assert.assertEquals(singleClass.getModifiers(), twinClass.getModifiers());
        Assert.assertEquals(singleClass.getSuperclass(), twinClass.getSuperclass());
        Assert.assertEquals(Arrays.asList(singleClass.getInterfaces()), Arrays.asList(twinClass.getInterfaces()));
        Assert.assertEquals(getMemberNames(singleClass.getFields()), getMemberNames(twinClass.getFields()));
        Assert.assertEquals(getMemberNames(singleClass.getClasses()), getMemberNames(twinClass.getClasses()));
        Set<String> expected = getMethodSignatures(singleClass.getMethods());
        for (Method method : singleClass.getDeclaredMethods())
        {
            if ("execute".equals(method.getName()) && Modifier.isPublic(method.getModifiers()))
            {
                expected.add(getMethodSignature(method).replace(" execute(", (method.getParameterCount() == 0) ? " executeWithKey(java.lang.String" : " executeWithKey(java.lang.String, "));
            }
        }
        for (Method method : singleClass.getMethods())
        {
            if ((method.getParameterCount() > 0) && (method.getParameterTypes()[0] == ServiceRunnerInput.class))
            {
                expected.add(getMethodSignature(method).replace(" " + method.getName() + "(", " " + method.getName() + "WithKey(java.lang.String, "));
            }
        }
        Assert.assertEquals(getMethodSignatures(singleClass.getMethods()).size() + 6, expected.size());
        Assert.assertEquals(twinClass.getName(), expected, getMethodSignatures(twinClass.getMethods()));
        Assert.assertEquals(singleClass.getConstructors().length, twinClass.getConstructors().length);
        for (Constructor<?> constructor : singleClass.getConstructors())
        {
            Assert.assertEquals(constructor.toString(), constructor.getModifiers(), twinClass.getConstructor(constructor.getParameterTypes()).getModifiers());
        }
    }

    private static Set<String> getMemberNames(Object[] members)
    {
        return Arrays.stream(members).map(m -> (m instanceof Field) ? (((Field) m).getGenericType().getTypeName() + " " + ((Field) m).getName()) : ((Class<?>) m).getName()).collect(Collectors.toCollection(TreeSet::new));
    }

    private static List<String> getGraphFetchCrossAssociationKeyNames(ServiceRunner runner)
    {
        return runner.getGraphFetchCrossAssociationKeys().stream().map(GraphFetchCrossAssociationKeys::getName).collect(Collectors.toList());
    }

    private static MutableSet<String> collectFieldNames(JsonNode node, MutableSet<String> names)
    {
        node.fieldNames().forEachRemaining(names::add);
        node.elements().forEachRemaining(child -> collectFieldNames(child, names));
        return names;
    }

    private static Set<String> getJavaSources(Path directory) throws IOException
    {
        try (Stream<Path> paths = Files.walk(directory, Integer.MAX_VALUE))
        {
            return paths.map(directory::relativize).map(Path::toString).filter(s -> s.endsWith(".java")).collect(Collectors.toSet());
        }
    }

    private static Set<String> getMethodSignatures(Method[] methods)
    {
        return Arrays.stream(methods).map(TestServiceExecutionGenerator::getMethodSignature).collect(Collectors.toCollection(TreeSet::new));
    }

    private static String getMethodSignature(Method method)
    {
        return Modifier.toString(method.getModifiers()) + " " + method.getGenericReturnType().getTypeName() + " " + method.getName() +
                Arrays.stream(method.getGenericParameterTypes()).map(Type::getTypeName).collect(Collectors.joining(", ", "(", ")")) +
                Arrays.stream(method.getGenericExceptionTypes()).map(Type::getTypeName).collect(Collectors.joining(", ", " throws ", ""));
    }

    private static List<String> describeServiceVariables(Class<?> serviceClass, ClassLoader classLoader) throws Exception
    {
        try (JavaHelper.ThreadContextClassLoaderScope ignored = JavaHelper.withCurrentThreadContextClassLoader(classLoader))
        {
            return ((ServiceRunner) serviceClass.getConstructor().newInstance()).getServiceVariables().stream()
                    .map(v -> v.getName() + " " + v.getType().getSimpleName() + " [" + (v.isOptional() ? 0 : 1) + ".." + (v.isToMany() ? "*" : "1") + "]")
                    .collect(Collectors.toList());
        }
    }

    private List<JsonNode> assertCallerBindsAndRunsTheSameAgainstTheTwin(String className, String source, Path singleClasses, Path twinClasses, SerializationFormat format) throws Exception
    {
        Path callerAgainstSingle = this.tmpFolder.newFolder().toPath();
        Path callerAgainstTwin = this.tmpFolder.newFolder().toPath();
        Assert.assertEquals(Collections.emptyList(), compileCaller(className, source, singleClasses, callerAgainstSingle));
        Assert.assertEquals(Collections.emptyList(), compileCaller(className, source, twinClasses, callerAgainstTwin));
        String classFile = "org/finos/caller/" + className + ".class";
        Assert.assertArrayEquals(Files.readAllBytes(callerAgainstSingle.resolve(classFile)), Files.readAllBytes(callerAgainstTwin.resolve(classFile)));

        List<JsonNode> results = runCaller(className, callerAgainstSingle, singleClasses, format);
        Assert.assertEquals(results, runCaller(className, callerAgainstSingle, twinClasses, format));
        Assert.assertEquals(results, runCaller(className, callerAgainstTwin, twinClasses, format));
        return results;
    }

    private List<String> compileCaller(String className, String source, Path serviceClasses, Path outputDirectory) throws IOException
    {
        Path sourceFile = this.tmpFolder.newFolder().toPath().resolve(className + ".java");
        Files.write(sourceFile, source.getBytes(StandardCharsets.UTF_8));
        DiagnosticCollector<JavaFileObject> diagnosticCollector = new DiagnosticCollector<>();
        List<String> options = Arrays.asList("--release", "8", "-classpath", CLASSPATH + File.pathSeparator + serviceClasses, "-d", outputDirectory.toString());
        ToolProvider.getSystemJavaCompiler().getTask(null, null, diagnosticCollector, options, null, Collections.singletonList(new SourceFile(sourceFile))).call();
        return diagnosticCollector.getDiagnostics().stream().filter(d -> d.getKind() == Diagnostic.Kind.ERROR).map(Object::toString).collect(Collectors.toList());
    }

    private static List<JsonNode> runCaller(String className, Path callerClasses, Path serviceClasses, SerializationFormat format) throws Exception
    {
        ClassLoader classLoader = newClassLoader(callerClasses, serviceClasses);
        try (JavaHelper.ThreadContextClassLoaderScope ignored = JavaHelper.withCurrentThreadContextClassLoader(classLoader))
        {
            List<JsonNode> results = Lists.mutable.empty();
            for (Object result : (List<?>) classLoader.loadClass("org.finos.caller." + className).getMethod("call").invoke(null))
            {
                if (result instanceof StreamingResult)
                {
                    ByteArrayOutputStream stream = new ByteArrayOutputStream();
                    ((StreamingResult) result).stream(stream, format);
                    results.add(OBJECT_MAPPER.readTree(stream.toByteArray()));
                }
                else
                {
                    results.add(OBJECT_MAPPER.readTree((String) result));
                }
            }
            return results;
        }
    }

    private static ClassLoader newClassLoader(Path... classDirectories) throws IOException
    {
        URL[] urls = new URL[classDirectories.length];
        for (int i = 0; i < classDirectories.length; i++)
        {
            urls[i] = classDirectories[i].toUri().toURL();
        }
        return new URLClassLoader(urls, Thread.currentThread().getContextClassLoader());
    }

    private static Service newDefaultKeyTwin(Service single, String name)
    {
        return newDefaultKeyTwin(single, name, "default", "other");
    }

    private static Service newDefaultKeyTwin(Service single, String name, String defaultKey, String... otherKeys)
    {
        PureSingleExecution singleExecution = (PureSingleExecution) single.execution;
        PureMultiExecution multiExecution = new PureMultiExecution();
        multiExecution.func = singleExecution.func;
        multiExecution.executionKey = "key";
        multiExecution.defaultKey = defaultKey;
        multiExecution.executionParameters = Lists.mutable.with(newKeyedExecutionParameter(defaultKey, singleExecution));
        for (String key : otherKeys)
        {
            multiExecution.executionParameters.add(newKeyedExecutionParameter(key, singleExecution));
        }
        return newService(single._package, name, single.pattern, multiExecution);
    }

    private static KeyedExecutionParameter newKeyedExecutionParameter(String key, KeyedExecutionParameter model)
    {
        KeyedExecutionParameter parameter = new KeyedExecutionParameter();
        parameter.key = key;
        parameter.mapping = model.mapping;
        parameter.runtime = model.runtime;
        return parameter;
    }

    private static KeyedExecutionParameter newKeyedExecutionParameter(String key, PureSingleExecution execution)
    {
        KeyedExecutionParameter parameter = new KeyedExecutionParameter();
        parameter.key = key;
        parameter.mapping = execution.mapping;
        parameter.runtime = execution.runtime;
        return parameter;
    }

    private static Service newSingleExecutionService(Service model, String name, Variable... parameters)
    {
        PureSingleExecution modelExecution = (PureSingleExecution) model.execution;
        PureSingleExecution execution = new PureSingleExecution();
        execution.func = new LambdaFunction();
        execution.func.body = modelExecution.func.body;
        execution.func.parameters = Arrays.asList(parameters);
        execution.mapping = modelExecution.mapping;
        execution.runtime = modelExecution.runtime;
        return newService(model._package, name, "/" + name, execution);
    }

    private static Service newService(String _package, String name, String pattern, Execution execution)
    {
        Service service = new Service();
        service._package = _package;
        service.name = name;
        service.pattern = pattern;
        service.execution = execution;
        return service;
    }

    private static String getModelToModelOutput(String fullName)
    {
        return "{\"builder\":{\"_type\":\"json\"},\"values\":{\"defects\":[],\"source\":{\"defects\":[],\"source\":{\"number\":1,\"record\":\"{\\\"firstName\\\":\\\"firstName 73\\\",\\\"lastName\\\":\\\"lastName 79\\\",\\\"age\\\":27}\"}," +
                "\"value\":{\"age\":27,\"firstName\":\"firstName 73\",\"lastName\":\"lastName 79\"}},\"value\":{\"age\":27,\"fullName\":\"" + fullName + "\"}}}";
    }

    private static void assertServiceVariables(ServiceRunner runner, ServiceVariable... serviceVariables)
    {
        List<ServiceVariable> parameters = runner.getServiceVariables();
        Assert.assertEquals(serviceVariables.length, parameters.size());
        for (int i = 0; i < serviceVariables.length; i++)
        {
            ServiceVariable expected = serviceVariables[i];
            ServiceVariable actual = parameters.get(i);

            Assert.assertEquals(expected.getName(), actual.getName());
            Assert.assertEquals(expected.getType(), actual.getType());
            Assert.assertEquals(expected.isOptional(), actual.isOptional());
            Assert.assertEquals(expected.isToMany(), actual.isToMany());
        }
    }

    private ServiceRunner findServiceRunnerByPath(String servicePath)
    {
        return StreamSupport.stream(Spliterators.spliteratorUnknownSize(ServiceLoader.load(ServiceRunner.class).iterator(), Spliterator.ORDERED), false)
                .filter(x -> servicePath.equals(x.getServicePath()))
                .findFirst().orElse(null);
    }

    private void assertExecuteMethods(ClassLoader classLoader, String className, Class<?>... parameterTypes)
    {
        try
        {
            Class<?> cls = classLoader.loadClass(className);
            TestServiceExecutionClassGenerator.assertExecuteMethodsExist(cls, parameterTypes);
        }
        catch (ClassNotFoundException e)
        {
            Assert.fail(e.getMessage());
        }
    }

    private Service getService(String servicePath)
    {
        return Objects.requireNonNull(SERVICES.get(servicePath), servicePath);
    }

    private FunctionJar getFunctionJar(String functionJarPath)
    {
        return Objects.requireNonNull(FUNCTIONJARS.get(functionJarPath), functionJarPath);
    }

    private Collection<Service> getAllServices()
    {
        return SERVICES.values();
    }

    private ClassLoader generateAndCompile(String packagePrefix, Service service) throws IOException
    {
        return generateAndCompile(packagePrefix, Collections.singletonList(service));
    }

    private ClassLoader generateAndCompile(String packagePrefix, Collection<? extends Service> services) throws IOException
    {
        return generateAndCompile(packagePrefix, services, this.generatedSourcesDirectory, this.classesDirectory);
    }

    private ClassLoader generateAndCompile(String packagePrefix, Collection<? extends Service> services, Path generatedSourcesDirectory, Path classesDirectory) throws IOException
    {
        return generateAndCompile(packagePrefix, services, PURE_MODEL, generatedSourcesDirectory, classesDirectory);
    }

    private ClassLoader generateAndCompile(String packagePrefix, Collection<? extends Service> services, PureModel pureModel, Path generatedSourcesDirectory, Path classesDirectory) throws IOException
    {
        ServiceExecutionGenerator generator = ServiceExecutionGenerator.newBuilder()
                .withServices(services)
                .withPureModel(pureModel)
                .withPackagePrefix(packagePrefix)
                .withOutputDirectories(generatedSourcesDirectory, classesDirectory)
                .withPlanGeneratorExtensions(ServiceLoader.load(PlanGeneratorExtension.class))
                .withPureCoreExtensions(ServiceLoader.load(LegendPureCoreExtension.class))
                .withClientVersion("vX_X_X")
                .build();
        generator.generate();

        // Generate
        Set<String> enumClasses = LazyIterate.flatCollect(services, s -> ((PureExecution) s.execution).func.parameters)
                .collectIf(
                        p -> !PrimitiveUtilities.isPrimitiveTypeName(((PackageableType) p.genericType.rawType).fullPath),
                        p -> org.finos.legend.pure.m3.navigation.PackageableElement.PackageableElement.getUserPathForPackageableElement(pureModel.getEnumeration(((PackageableType) p.genericType.rawType).fullPath, null)),
                        Sets.mutable.empty());

        // Check generated files
        String separator = this.tmpFolder.getRoot().toPath().getFileSystem().getSeparator();

        // Check execution plan resources generated
        Set<String> expectedResources = services.stream().flatMap(s -> getPlanResourceNames(s).stream()).map(n -> "plans" + separator + getPackagePrefix(packagePrefix, separator) + n.replace("/", separator)).collect(Collectors.toSet());
        expectedResources.add("META-INF" + separator + "services" + separator + ServiceRunner.class.getCanonicalName());
        Set<String> actualResources = Files.walk(classesDirectory, Integer.MAX_VALUE).filter(Files::isRegularFile).map(classesDirectory::relativize).map(Path::toString).collect(Collectors.toSet());
        Assert.assertEquals(expectedResources, actualResources);

        // Check class files generated
        Set<String> expectedJavaSources = services.stream().map(s -> getPackagePrefix(packagePrefix, separator) + s.getPath().replace(EntityPaths.PACKAGE_SEPARATOR, separator) + ".java").collect(Collectors.toSet());
        enumClasses.forEach(v -> expectedJavaSources.add(getPackagePrefix(packagePrefix, separator) + Arrays.stream(v.split(EntityPaths.PACKAGE_SEPARATOR)).map(JavaSourceHelper::toValidJavaIdentifier).collect(Collectors.joining(generatedSourcesDirectory.getFileSystem().getSeparator())) + ".java"));
        Set<String> actualJavaSources = Files.walk(generatedSourcesDirectory, Integer.MAX_VALUE).map(generatedSourcesDirectory::relativize).map(Path::toString).filter(s -> s.endsWith(".java")).collect(Collectors.toSet());
        if (!actualJavaSources.containsAll(expectedJavaSources))
        {
            Assert.fail(expectedJavaSources.stream().filter(c -> !actualJavaSources.contains(c)).sorted().collect(Collectors.joining(", ", "Missing Java sources: ", "")));
        }

        // Compile
        JavaCompiler compiler = ToolProvider.getSystemJavaCompiler();
        DiagnosticCollector<JavaFileObject> diagnosticCollector = new DiagnosticCollector<>();
        MemoryFileManager fileManager = new MemoryFileManager(compiler);
        List<SourceFile> javaSources = Files.walk(generatedSourcesDirectory, Integer.MAX_VALUE).filter(p -> p.getFileName().toString().endsWith(".java")).map(SourceFile::new).collect(Collectors.toList());
        JavaCompiler.CompilationTask task = compiler.getTask(null, fileManager, diagnosticCollector, Arrays.asList("--release", "8", "-classpath", CLASSPATH), null, javaSources);
        if (!task.call())
        {
            Assert.fail(diagnosticCollector.getDiagnostics().toString());
        }
        fileManager.writeClassJavaSources(classesDirectory, false, new VoidLog());

        // Create new classloader and check that everything expected is present
        ClassLoader classLoader = new URLClassLoader(new URL[]{classesDirectory.toUri().toURL()}, Thread.currentThread().getContextClassLoader());

        // Check plan resources
        List<String> missingPlanResources = services.stream()
                .flatMap(s -> getPlanResourceNames(s).stream())
                .map(n -> "plans/" + getPackagePrefix(packagePrefix, "/") + n)
                .filter(n -> classLoader.getResource(n) == null)
                .sorted()
                .collect(Collectors.toList());
        Assert.assertEquals(Collections.emptyList(), missingPlanResources);

        // Check service execution classes
        List<String> missingServiceExecutionClasses = services.stream()
                .map(s -> getPackagePrefix(packagePrefix, ".") + s.getPath().replace(EntityPaths.PACKAGE_SEPARATOR, "."))
                .filter(n ->
                {
                    try
                    {
                        classLoader.loadClass(n);
                        return false;
                    }
                    catch (ClassNotFoundException e)
                    {
                        return true;
                    }
                })
                .sorted()
                .collect(Collectors.toList());
        Assert.assertEquals(Collections.emptyList(), missingServiceExecutionClasses);

        // Check ServiceRunner provider configuration file
        InputStream serviceRunnerResourceStream = classLoader.getResourceAsStream("META-INF" + separator + "services" + separator + ServiceRunner.class.getCanonicalName());
        Assert.assertNotNull("ServiceRunner provider configuration file missing", serviceRunnerResourceStream);
        List<String> serviceRunnerProviders = new BufferedReader(new InputStreamReader(serviceRunnerResourceStream)).lines().collect(Collectors.toList());
        List<String> missingServiceProviders = services.stream()
                .map(PackageableElement::getPath)
                .filter(path -> !serviceRunnerProviders.contains(getPackagePrefix(packagePrefix, ".") + path.replace(EntityPaths.PACKAGE_SEPARATOR, ".")))
                .sorted()
                .collect(Collectors.toList());
        Assert.assertEquals(Collections.emptyList(), missingServiceProviders);
        return classLoader;
    }

    private static List<String> getPlanResourceNames(Service service)
    {
        String path = service.getPath().replace(EntityPaths.PACKAGE_SEPARATOR, "/");
        List<String> names = Lists.mutable.with(path + ".json");
        PureMultiExecution defaultKeyExecution = ServiceExecutionClassGenerator.getDefaultKeyMultiExecution(service);
        if (defaultKeyExecution != null)
        {
            for (int i = 0; i < defaultKeyExecution.executionParameters.size(); i++)
            {
                if (!defaultKeyExecution.executionParameters.get(i).key.equals(defaultKeyExecution.defaultKey))
                {
                    names.add(path + ".key" + i + ".json");
                }
            }
        }
        return names;
    }

    private Path generateAndCompileInNewFolders(String folderPrefix, Collection<? extends Service> services) throws IOException
    {
        Path classes = this.tmpFolder.newFolder(folderPrefix + "-classes").toPath();
        generateAndCompile("org.finos", services, this.tmpFolder.newFolder(folderPrefix + "-generated-sources", "java").toPath(), classes);
        return classes;
    }

    private ClassLoader generateAndCompileFunctionJar(String packagePrefix, Collection<? extends FunctionJar> functionJars) throws IOException
    {
        ServiceExecutionGenerator generator = ServiceExecutionGenerator.newBuilder()
                .withFunctionJars(functionJars)
                .withPureModel(PURE_MODEL)
                .withPureModelContextData(PURE_MODEL_CONTEXT_DATA)
                .withPackagePrefix(packagePrefix)
                .withOutputDirectories(this.generatedSourcesDirectory, this.classesDirectory)
                .withPlanGeneratorExtensions(ServiceLoader.load(PlanGeneratorExtension.class))
                .withPureCoreExtensions(ServiceLoader.load(LegendPureCoreExtension.class))
                .withClientVersion("vX_X_X")
                .build();

        return generateAndCompileFunctionJarUtil(generator, packagePrefix, functionJars);
    }

    private ClassLoader generateAndCompileFunctionJarWithExecutorService(String packagePrefix, Collection<? extends FunctionJar> functionJars) throws IOException
    {
        ServiceExecutionGenerator generator = ServiceExecutionGenerator.newBuilder()
                .withFunctionJars(functionJars)
                .withPureModel(PURE_MODEL)
                .withPureModelContextData(PURE_MODEL_CONTEXT_DATA)
                .withPackagePrefix(packagePrefix)
                .withOutputDirectories(this.generatedSourcesDirectory, this.classesDirectory)
                .withPlanGeneratorExtensions(ServiceLoader.load(PlanGeneratorExtension.class))
                .withPureCoreExtensions(ServiceLoader.load(LegendPureCoreExtension.class))
                .withClientVersion("vX_X_X")
                .withParallelism(2)
                .build();

        return generateAndCompileFunctionJarUtil(generator, packagePrefix, functionJars);
    }

    private ClassLoader generateAndCompileFunctionJarUtil(ServiceExecutionGenerator generator, String packagePrefix, Collection<? extends FunctionJar> functionJars) throws IOException
    {
        generator.generate();

        // Generate
        Set<String> enumClasses = LazyIterate.flatCollect(functionJars, j -> ServiceExecutionGenerator.getFunctionJarParameters(j, PURE_MODEL_CONTEXT_DATA))
                .collectIf(
                        p -> !PrimitiveUtilities.isPrimitiveTypeName(((PackageableType) p.genericType.rawType).fullPath),
                        p -> org.finos.legend.pure.m3.navigation.PackageableElement.PackageableElement.getUserPathForPackageableElement(PURE_MODEL.getEnumeration(((PackageableType) p.genericType.rawType).fullPath, null)),
                        Sets.mutable.empty());

        // Check generated files
        String separator = this.tmpFolder.getRoot().toPath().getFileSystem().getSeparator();

        // Check execution plan resources generated
        Set<String> expectedResources = functionJars.stream().map(s -> "plans" + separator + getPackagePrefix(packagePrefix, separator) + s.getPath().replace(EntityPaths.PACKAGE_SEPARATOR, separator) + ".json").collect(Collectors.toSet());
        expectedResources.add("META-INF" + separator + "services" + separator + ServiceRunner.class.getCanonicalName());
        Set<String> actualResources = Files.walk(this.classesDirectory, Integer.MAX_VALUE).filter(Files::isRegularFile).map(this.classesDirectory::relativize).map(Path::toString).collect(Collectors.toSet());
        Assert.assertEquals(expectedResources, actualResources);

        // Check class files generated
        Set<String> expectedJavaSources = functionJars.stream().map(s -> getPackagePrefix(packagePrefix, separator) + s.getPath().replace(EntityPaths.PACKAGE_SEPARATOR, separator) + ".java").collect(Collectors.toSet());
        enumClasses.forEach(v -> expectedJavaSources.add(getPackagePrefix(packagePrefix, separator) + Arrays.stream(v.split(EntityPaths.PACKAGE_SEPARATOR)).map(JavaSourceHelper::toValidJavaIdentifier).collect(Collectors.joining(this.generatedSourcesDirectory.getFileSystem().getSeparator())) + ".java"));
        Set<String> actualJavaSources = Files.walk(this.generatedSourcesDirectory, Integer.MAX_VALUE).map(this.generatedSourcesDirectory::relativize).map(Path::toString).filter(s -> s.endsWith(".java")).collect(Collectors.toSet());
        if (!actualJavaSources.containsAll(expectedJavaSources))
        {
            Assert.fail(expectedJavaSources.stream().filter(c -> !actualJavaSources.contains(c)).sorted().collect(Collectors.joining(", ", "Missing Java sources: ", "")));
        }

        // Compile
        JavaCompiler compiler = ToolProvider.getSystemJavaCompiler();
        DiagnosticCollector<JavaFileObject> diagnosticCollector = new DiagnosticCollector<>();
        MemoryFileManager fileManager = new MemoryFileManager(compiler);
        List<SourceFile> javaSources = Files.walk(this.generatedSourcesDirectory, Integer.MAX_VALUE).filter(p -> p.getFileName().toString().endsWith(".java")).map(SourceFile::new).collect(Collectors.toList());
        JavaCompiler.CompilationTask task = compiler.getTask(null, fileManager, diagnosticCollector, Arrays.asList("--release", "8", "-classpath", CLASSPATH), null, javaSources);
        if (!task.call())
        {
            Assert.fail(diagnosticCollector.getDiagnostics().toString());
        }
        fileManager.writeClassJavaSources(this.classesDirectory, false, new VoidLog());

        // Create new classloader and check that everything expected is present
        ClassLoader classLoader = new URLClassLoader(new URL[]{this.classesDirectory.toUri().toURL()}, Thread.currentThread().getContextClassLoader());

        // Check plan resources
        List<String> missingPlanResources = functionJars.stream()
                .map(s -> "plans/" + getPackagePrefix(packagePrefix, "/") + s.getPath().replace(EntityPaths.PACKAGE_SEPARATOR, "/") + ".json")
                .filter(n -> classLoader.getResource(n) == null)
                .sorted()
                .collect(Collectors.toList());
        Assert.assertEquals(Collections.emptyList(), missingPlanResources);

        // Check function jar execution classes
        List<String> missingServiceExecutionClasses = functionJars.stream()
                .map(s -> getPackagePrefix(packagePrefix, ".") + s.getPath().replace(EntityPaths.PACKAGE_SEPARATOR, "."))
                .filter(n ->
                {
                    try
                    {
                        classLoader.loadClass(n);
                        return false;
                    }
                    catch (ClassNotFoundException e)
                    {
                        return true;
                    }
                })
                .sorted()
                .collect(Collectors.toList());
        Assert.assertEquals(Collections.emptyList(), missingServiceExecutionClasses);

        // Check ServiceRunner provider configuration file
        InputStream serviceRunnerResourceStream = classLoader.getResourceAsStream("META-INF" + separator + "services" + separator + ServiceRunner.class.getCanonicalName());
        Assert.assertNotNull("ServiceRunner provider configuration file missing", serviceRunnerResourceStream);
        List<String> serviceRunnerProviders = new BufferedReader(new InputStreamReader(serviceRunnerResourceStream)).lines().collect(Collectors.toList());
        List<String> missingServiceProviders = functionJars.stream()
                .map(PackageableElement::getPath)
                .filter(path -> !serviceRunnerProviders.contains(getPackagePrefix(packagePrefix, ".") + path.replace(EntityPaths.PACKAGE_SEPARATOR, ".")))
                .sorted()
                .collect(Collectors.toList());
        Assert.assertEquals(Collections.emptyList(), missingServiceProviders);
        return classLoader;
    }

    private static String getPackagePrefix(String packagePrefix, String separator)
    {
        return (packagePrefix == null) ? "" : (packagePrefix.replace(".", separator) + separator);
    }

    private static void assertJsonResult(String expected, Result actual)
    {
        JsonNode expectedJson;
        JsonNode actualJson;
        try
        {
            expectedJson = OBJECT_MAPPER.readTree(expected);
            actualJson = getResultJson(actual);
        }
        catch (IOException e)
        {
            throw new RuntimeException(e);
        }
        Assert.assertEquals(expectedJson, actualJson);
    }

    private static JsonNode getResultJson(Result result) throws IOException
    {
        if (result instanceof JsonStreamingResult)
        {
            JsonStreamingResult jsonResult = (JsonStreamingResult) result;
            String json = jsonResult.flush(jsonResult.getSerializer(SerializationFormat.DEFAULT));
            return OBJECT_MAPPER.readTree(json);
        }
        throw new IllegalArgumentException("Could not get Json from result: " + result);
    }

    private static class SourceFile extends SimpleJavaFileObject
    {
        private final Path path;

        private SourceFile(Path path)
        {
            super(path.toUri(), Kind.SOURCE);
            this.path = path;
        }

        @Override
        public CharSequence getCharContent(boolean ignoreEncodingErrors) throws IOException
        {
            return new String(Files.readAllBytes(this.path), StandardCharsets.UTF_8);
        }

        @Override
        public InputStream openInputStream() throws IOException
        {
            return Files.newInputStream(this.path);
        }
    }

}
