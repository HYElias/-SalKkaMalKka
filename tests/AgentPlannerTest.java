import com.example.smartshopping.AgentPlanner;
import java.time.LocalDate;
import java.util.Arrays;

public final class AgentPlannerTest {
  private static void require(boolean ok, String why){if(!ok)throw new AssertionError(why);}
  public static void main(String[] args){
    LocalDate day=LocalDate.of(2026,11,12);
    AgentPlanner.Candidate rice=new AgentPlanner.Candidate("쌀","2026-10-23",31900,35000,0.87,false);
    AgentPlanner.Candidate tissues=new AgentPlanner.Candidate("휴지","2026-10-23",16900,20000,0.75,false);
    AgentPlanner.Candidate detergent=new AgentPlanner.Candidate("세제","2026-10-23",12900,15000,0.20,false);
    AgentPlanner.Plan budget=AgentPlanner.create(Arrays.asList(rice,tissues,detergent),40000,day);
    require(budget.selectedCount()==1,"budget must exclude second eligible item");
    require(budget.estimatedTotal==31900,"estimated total");
    require(budget.remainingAfter==8100,"remaining budget");
    require(!budget.decisions.get(1).selected,"second item must be blocked by budget");
    require(!budget.decisions.get(2).selected,"low probability filtered");
    AgentPlanner.Plan old=AgentPlanner.create(Arrays.asList(
      new AgentPlanner.Candidate("old","2026-08-05",500,700,0.98,false)),30000,day);
    require(old.selectedCount()==0,"stale price must not be recommended");
    AgentPlanner.Plan noTraining=AgentPlanner.create(Arrays.asList(
      new AgentPlanner.Candidate("unknown","2026-10-23",500,700,-1,false)),30000,day);
    require(noTraining.selectedCount()==0,"insufficient training must not be inferred");
    AgentPlanner.Plan pause=AgentPlanner.create(Arrays.asList(
      new AgentPlanner.Candidate("pause","2026-10-23",500,700,0.98,true)),30000,day);
    require(pause.selectedCount()==0,"snoozed item must not reappear");
    AgentPlanner.Plan threshold=AgentPlanner.create(Arrays.asList(
      new AgentPlanner.Candidate("threshold","2026-10-23",500,700,0.50,false)),30000,day);
    require(threshold.selectedCount()==1,"threshold should accept exact 0.5");
    AgentPlanner.Plan costly=AgentPlanner.create(Arrays.asList(
      new AgentPlanner.Candidate("costly","2026-10-23",800,500,0.99,false)),30000,day);
    require(costly.selectedCount()==0,"above goal price must not be recommended");
    AgentPlanner.Plan zeroBudget=AgentPlanner.create(Arrays.asList(rice),-10,day);
    require(zeroBudget.selectedCount()==0,"negative budget must be treated as zero");
    System.out.println("AgentPlanner: 8 behavior checks passed");
  }
}
