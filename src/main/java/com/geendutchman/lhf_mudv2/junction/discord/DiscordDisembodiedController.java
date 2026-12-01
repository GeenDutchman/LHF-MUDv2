package com.geendutchman.lhf_mudv2.junction.discord;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Component;

import com.geendutchman.lhf_mudv2.display.Examinable;
import com.geendutchman.lhf_mudv2.display.Examinable.Name;
import com.geendutchman.lhf_mudv2.entities.entity.IEntityID;
import com.geendutchman.lhf_mudv2.execution.Event;
import com.geendutchman.lhf_mudv2.execution.MessageBus;
import com.geendutchman.lhf_mudv2.execution.MessageContext;
import com.geendutchman.lhf_mudv2.execution.commandline.ACommandLineGenerator.CommandLineGenerator;
import com.geendutchman.lhf_mudv2.junction.common.DisembodiedController;
import com.google.common.base.Preconditions;

import net.dv8tion.jda.api.entities.User;

@Component
public class DiscordDisembodiedController extends DisembodiedController {
    private final static Examinable.Name NAME = new Examinable.Name("Discord Disembodied Controller");
    private final DiscordApi api;

    DiscordDisembodiedController(@Autowired MessageBus bus, @Autowired CommandLineGenerator generator,
            @Autowired DiscordApi discord) {
        super(bus, generator);
        Preconditions.checkNotNull(discord, "DiscordAPI should not be null");
        this.api = discord;
    }

    @Override
    public void register() {
        if (this.getClass() == DiscordDisembodiedController.class) {
            this.bus.registerProcessorDefault(this, DiscordDisembodiedEntity.ENTITY_CLASS_DISEMBODIED_DISCORD);
        } else {
            this.bus.registerProcessor(this);
        }
    }

    @Override
    protected Name name() {
        return DiscordDisembodiedController.NAME;
    }

    @Override
    public final MessageProcessingResult process(MessageContext context, Event event) {
        if (event == null) {
            return MessageProcessingResult.Failed("cannot handle null event");
        }
        if (context == null) {
            return MessageProcessingResult.Failed("must have non-nil context");
        }
        final IEntityID destinationId = context.getDestination().baseId();
        if (destinationId == null) {
            return MessageProcessingResult.Failed("Cannot get destination id");
        }
        final User user = this.api.getUser(destinationId).orElse(null);
        if (user == null) {
            this.logger.atWarn().addKeyValue("event", event).addKeyValue("destinationId", destinationId)
                    .log("No user found for destination id!");
            return MessageProcessingResult.Failed("No user found for destination id");
        }
        MessageProcessingResult result = MessageProcessingResult.Handled();
        user.openPrivateChannel().useCache(false).flatMap(channel -> {
            // TODO: some sort of AbstractFactory for message strategies
            this.logger.atTrace().addKeyValue("channel-enabled", channel.canTalk())
                    .addKeyValue("channel", channel.getName()).log("This is the private channel");
            return channel.sendMessage(event.description().printIt()).setNonce(event.tsid().toString());
        }).queue(success -> {
            this.logger.atTrace().addKeyValue("DiscordTag", user.getAsTag())
                    .addKeyValue("success", success.getContentRaw())
                    .log("Sent message");
        }, fail -> {
            this.logger.atError().setCause(fail)
                    .addKeyValue("DiscordTag", user.getAsTag()).addKeyValue("event", event)
                    .addKeyValue("destinationId", destinationId).log("Failed to send message to disembodied user");
        });
        return result;
    }

}
