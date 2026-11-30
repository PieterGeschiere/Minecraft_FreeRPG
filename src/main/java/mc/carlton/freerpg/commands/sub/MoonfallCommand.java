package mc.carlton.freerpg.commands.sub;

import java.util.List;
import org.bukkit.command.CommandSender;

/** /frpg moonfall enter | leave | status | modifier | reset. */
public class MoonfallCommand implements SubCommand {

  @Override
  public List<String> names() {
    return List.of("moonfall");
  }

  @Override
  public boolean execute(CommandSender sender, String[] args) {
    return mc.carlton.freerpg.dimension.MoonfallCommands.handle(sender, args);
  }
}
