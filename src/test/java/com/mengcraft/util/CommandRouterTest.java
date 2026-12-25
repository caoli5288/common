package com.mengcraft.util;

import org.junit.Assert;
import org.junit.Test;

import java.util.Arrays;

public class CommandRouterTest {

    String test;

    CommandRouter commandRouter = new CommandRouter()
            .addDefined("give $p $item", definition -> {
                definition.completion("p", (sender, context) -> Arrays.asList("alex", "bob"))
                        .completion("item", (sender, context) -> Arrays.asList("apple", "stick"))
                        .execution((sender, context) -> {
                            test = context.tag("p") + context.tag("item");
                            return true;
                        });
            });

    @Test
    public void literalWinsOverSameNamedArgumentAndOnlyLiteralsAreSuggested() {
        CommandRouter router = new CommandRouter()
                .addDefined("user $name", d -> d.execution((sender, ctx) -> "alex".equals(ctx.tag("name"))))
                .addDefined("user name", d -> d.execution((sender, ctx) -> ctx.tag("name") == null));

        Assert.assertEquals(Arrays.asList("name"), router.complete(null, new String[]{"user"}));
        Assert.assertEquals(true, router.execute(null, new String[]{"user", "name"}));
        Assert.assertEquals(true, router.execute(null, new String[]{"user", "alex"}));
    }

    @Test
    public void sharedArgumentsKeepRegistrationOrderAndCallbacks() {
        CommandRouter router = new CommandRouter()
                .addDefined("find $id", d -> d.execution((sender, ctx) -> "1".equals(ctx.tag("id"))))
                .addDefined("find $name", d -> d.execution((sender, ctx) ->
                        ctx.tag("id") == null && "alex".equals(ctx.tag("name"))))
                .addDefined("find $id", d -> d.validation("id", (sender, ctx) -> "1".equals(ctx.tag("id"))));

        Assert.assertEquals(true, router.execute(null, new String[]{"find", "1"}));
        Assert.assertEquals(true, router.execute(null, new String[]{"find", "alex"}));
        Assert.assertEquals(true, router.complete(null, new String[]{"find"}).isEmpty());
    }

    @Test
    public void testComplete() {
        Assert.assertEquals(Arrays.asList("give"), commandRouter.complete(null, new String[]{""}));
        Assert.assertEquals(Arrays.asList("give"), commandRouter.complete(null, new String[]{"giv"}));
        Assert.assertEquals(Arrays.asList("alex", "bob"), commandRouter.complete(null, new String[]{"give", ""}));
        Assert.assertEquals(Arrays.asList("apple", "stick"), commandRouter.complete(null, new String[]{"give", "alex", ""}));
        Assert.assertEquals(Arrays.asList("alex", "bob"), commandRouter.complete(null, new String[]{"give", "alex"}));
        commandRouter.execute(null, new String[]{"give", "alex", "apple"});
        Assert.assertEquals("alexapple", test);
    }
}
